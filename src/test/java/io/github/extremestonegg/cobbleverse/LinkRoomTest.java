package io.github.extremestonegg.cobbleverse;

import java.util.*;
import static io.github.extremestonegg.cobbleverse.LinkRoom.*;

/** No client, sockets, files, user progress or ROMs are required. */
public final class LinkRoomTest {
    private static final UUID HOST=new UUID(0,1),GUEST=new UUID(0,2),THIRD=new UUID(0,3);
    private static void check(boolean ok){if(!ok)throw new AssertionError();}
    private static Notice first(List<Notice> notices,State state){
        check(!notices.isEmpty()&&notices.getFirst().state()==state);
        return notices.getFirst();
    }
    private static void edition(GameProfile game,GameProfile other){
        var room=new LinkRoom(()->123456);
        var invitation=first(room.request(HOST,game,Action.CREATE,0,0,0),State.INVITE);
        long id=invitation.room();int pin=invitation.pin();
        check(pin>=100000 && pin<=999999 && invitation.to().equals(HOST) && invitation.peer()==null);
        check(room.privateScreen(HOST)&&!room.privateScreen(GUEST));
        check(room.request(HOST,game,Action.JOIN,pin,0,1).isEmpty());
        check(first(room.request(THIRD,other,Action.JOIN,pin,0,1),State.INVALID).room()==0);
        var joining=room.request(GUEST,game,Action.JOIN,pin,0,2);
        check(joining.size()==2&&joining.stream().allMatch(n->n.pin()==0&&n.room()==id));
        check(first(joining,State.REQUEST).peer().equals(GUEST)&&joining.getFirst().to().equals(HOST));
        check(joining.getLast().to().equals(GUEST)&&joining.getLast().state()==State.WAITING);
        check(room.privateScreen(GUEST));
        first(room.request(THIRD,game,Action.JOIN,pin,0,3),State.INVALID);
        check(room.request(THIRD,game,Action.ACCEPT,0,id,3).isEmpty());
        check(room.request(GUEST,game,Action.ACCEPT,0,id,3).isEmpty());
        check(room.request(HOST,other,Action.ACCEPT,0,id,3).isEmpty());
        check(room.request(HOST,game,Action.ACCEPT,0,id+1,3).isEmpty());
        var pair=room.request(HOST,game,Action.ACCEPT,0,id,3);
        check(pair.size()==2&&pair.stream().allMatch(n->n.game()==game&&n.pin()==0&&n.state()==State.PAIRED));
        check(room.request(HOST,game,Action.ACCEPT,0,id,3).isEmpty());
        check(room.request(THIRD,game,Action.LEAVE,0,id,3).isEmpty());
        room.request(HOST,game,Action.PULSE,0,id,30_000);
        room.request(GUEST,game,Action.PULSE,0,id,30_000);
        check(room.sweep(50_000).isEmpty());
        room.request(HOST,game,Action.PULSE,0,id,65_000);
        check(room.sweep(75_000).size()==2); // both clients must renew
        check(!room.privateScreen(HOST)&&!room.privateScreen(GUEST));
        var fresh=first(room.request(HOST,game,Action.CREATE,0,0,80_000),State.INVITE);
        check(fresh.room()!=id&&room.request(HOST,game,Action.LEAVE,0,id,81_000).isEmpty());
        check(room.leave(HOST).size()==1&&!room.privateScreen(HOST));
        first(room.request(GUEST,game,Action.JOIN,fresh.pin(),0,82_000),State.INVALID);
    }
    public static void main(String[] args){
        var games=GameProfile.values();
        for(int i=0;i<games.length;i++)edition(games[i],games[(i+1)%games.length]);
        var g=GameProfile.EMERALD;
        var r=new LinkRoom(()->0);
        var invite=first(r.request(HOST,g,Action.CREATE,0,0,0),State.INVITE);
        first(r.request(THIRD,g,Action.CREATE,0,0,1),State.SLOW); // bounded collision handling
        first(r.request(GUEST,g,Action.JOIN,invite.pin(),0,INVITE_MS),State.INVALID);
        first(r.sweep(INVITE_MS),State.EXPIRED);
        for(int i=0;i<5;i++)first(r.request(THIRD,g,Action.JOIN,888888,0,INVITE_MS),State.INVALID);
        first(r.request(THIRD,g,Action.JOIN,888888,0,INVITE_MS+1),State.SLOW);
        check(r.request(THIRD,g,Action.JOIN,888888,0,INVITE_MS+2).isEmpty());
        r.clear();
        var waiting=first(r.request(HOST,g,Action.CREATE,0,0,0),State.INVITE);
        r.request(GUEST,g,Action.JOIN,waiting.pin(),0,1);
        var decline=r.request(HOST,g,Action.LEAVE,0,waiting.room(),2);
        check(decline.size()==2&&decline.stream().allMatch(n->n.state()==State.CLOSED&&n.pin()==0));
        check(!r.privateScreen(HOST)&&!r.privateScreen(GUEST));
        r.request(HOST,g,Action.CREATE,0,0,1000);
        r.request(GUEST,g,Action.JOIN,waiting.pin(),0,1002);
        check(r.sweep(REQUEST_MS+1002).size()==2);
        // A consumed PIN may be issued again while the old pair is connected.
        // Neither an old disconnect nor a late leave may invalidate the new owner's invite.
        r.clear();
        var first=first(r.request(HOST,g,Action.CREATE,0,0,0),State.INVITE);
        r.request(GUEST,g,Action.JOIN,first.pin(),0,1);
        r.request(HOST,g,Action.ACCEPT,0,first.room(),2);
        var parallel=first(r.request(THIRD,g,Action.CREATE,0,0,3),State.INVITE);
        check(parallel.pin()==first.pin() && parallel.room()!=first.room());
        check(r.leave(GUEST).size()==2 && r.privateScreen(THIRD));
        check(r.request(HOST,g,Action.JOIN,parallel.pin(),0,4).size()==2);
        check(r.request(HOST,g,Action.LEAVE,0,first.room(),5).isEmpty());
        check(r.privateScreen(HOST)&&r.privateScreen(THIRD));
        r.clear();
        check(!r.privateScreen(HOST)&&!r.privateScreen(THIRD));
        System.out.println("Pareamento privado OK | "+games.length+" edições | consentimento, prazos, isolamento e desconexão");
    }
}
