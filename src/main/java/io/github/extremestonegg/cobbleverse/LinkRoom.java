package io.github.extremestonegg.cobbleverse;

import java.security.SecureRandom;
import java.util.*;
import java.util.function.IntSupplier;

/** Server-thread pairing. No persistence and no transport for saves, input or arbitrary bytes. */
final class LinkRoom {
    enum Action { CREATE, JOIN, ACCEPT, LEAVE, PULSE }
    enum State { INVITE, REQUEST, WAITING, PAIRED, CLOSED, EXPIRED, INVALID, SLOW }
    record Notice(UUID to, GameProfile game, State state, long room, UUID peer, int pin) {}
    private static final int CODE_MIN=100000,CODES=900000;
    static final int INVITE_MS=120_000,REQUEST_MS=30_000,LEASE_MS=45_000;
    private static final class Pair {
        final long id;
        final GameProfile game;
        final UUID host;
        final int pin;
        UUID guest;
        long hostUntil,guestUntil;
        boolean accepted;
        Pair(long id,GameProfile game,UUID host,int pin,long now){
            this.id=id;this.game=game;this.host=host;this.pin=pin;
            hostUntil=now+INVITE_MS;
        }
        boolean expired(long now){return now>=hostUntil || (guest!=null && now>=guestUntil);}
        Notice notice(UUID who,State state){
            return new Notice(who,game,state,id,host.equals(who)?guest:host,state==State.INVITE?pin:0);
        }
    }
    private static final class Budget {
        long start,notice;
        int attempts;
        Budget(long now){start=now;notice=now;}
    }
    private final Map<UUID,Pair> members=new HashMap<>();
    private final Map<Integer,Pair> invites=new HashMap<>();
    private final Map<UUID,Budget> limits=new HashMap<>();
    private final IntSupplier next;
    private long sequence;
    LinkRoom(){
        var random=new SecureRandom();
        next=()->random.nextInt(CODES);
    }
    LinkRoom(IntSupplier next){this.next=next;}
    boolean privateScreen(UUID id){return members.containsKey(id);}

    // Check the session id even on leave. A delayed packet cannot close a newer pair.
    List<Notice> request(UUID player,GameProfile game,Action action,int pin,long id,long now){
        var pair=members.get(player);
        if(pair!=null && pair.expired(now))return end(pair,State.EXPIRED);
        if(action==Action.CREATE || action==Action.JOIN){
            if(pair!=null || id!=0)return List.of();
            var budget=limits.computeIfAbsent(player,k->new Budget(now));
            if(now-budget.start>=30_000){budget.start=now;budget.attempts=0;}
            if(++budget.attempts>5){
                if(now<budget.notice)return List.of();
                budget.notice=now+3000;
                return error(player,game,State.SLOW);
            }
            if(action==Action.CREATE){
                for(int attempt=0;attempt<16;attempt++){
                    int code=CODE_MIN+next.getAsInt();
                    if(invites.containsKey(code))continue;
                    var invite=new Pair(++sequence,game,player,code,now);
                    members.put(player,invite);
                    invites.put(code,invite);
                    return List.of(invite.notice(player,State.INVITE));
                }
                return error(player,game,State.SLOW);
            }
            var invite=invites.get(pin);
            if(invite==null||invite.game!=game||invite.expired(now))return error(player,game,State.INVALID);
            invites.remove(pin);
            invite.guest=player;
            invite.guestUntil=invite.hostUntil=now+REQUEST_MS;
            members.put(player,invite);
            return List.of(invite.notice(invite.host,State.REQUEST),invite.notice(player,State.WAITING));
        }
        if(pair==null||pair.id!=id || pair.game!=game)return List.of();
        if(action==Action.LEAVE)return end(pair,State.CLOSED);
        if(action==Action.ACCEPT && !pair.accepted && pair.host.equals(player) && pair.guest!=null){
            pair.accepted=true;
            pair.guestUntil=pair.hostUntil=now+LEASE_MS;
            return List.of(pair.notice(pair.host,State.PAIRED),pair.notice(pair.guest,State.PAIRED));
        }
        if(action==Action.PULSE && pair.accepted){
            if(pair.host.equals(player))pair.hostUntil=now+LEASE_MS;
            else pair.guestUntil=now+LEASE_MS;
        }
        return List.of();
    }

    private List<Notice> error(UUID player,GameProfile game,State state){
        return List.of(new Notice(player,game,state,0,null,0));
    }
    private List<Notice> end(Pair pair,State why){
        invites.remove(pair.pin,pair);
        members.remove(pair.host);
        if(pair.guest==null)return List.of(pair.notice(pair.host,why));
        members.remove(pair.guest);
        return List.of(pair.notice(pair.host,why),pair.notice(pair.guest,why));
    }
    List<Notice> leave(UUID player){
        var pair=members.get(player);
        return pair==null?List.of():end(pair,State.CLOSED);
    }
    List<Notice> sweep(long now){
        limits.values().removeIf(b->now-b.start>=30_000);
        if(members.isEmpty())return List.of();
        var expired=new ArrayList<Pair>();
        members.forEach((id,pair)->{if(id.equals(pair.host)&&pair.expired(now))expired.add(pair);});
        if(expired.isEmpty())return List.of();
        var messages=new ArrayList<Notice>();
        for(var p:expired)messages.addAll(end(p,State.EXPIRED));
        return messages;
    }
    void clear(){members.clear();invites.clear();limits.clear();}
}
