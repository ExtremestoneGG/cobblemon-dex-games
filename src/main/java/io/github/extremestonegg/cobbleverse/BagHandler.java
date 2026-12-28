package io.github.extremestonegg.cobbleverse;

import java.util.*;
import java.util.concurrent.*;
import net.minecraft.entity.player.*;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.screen.*;
import net.minecraft.screen.slot.*;
import net.minecraft.server.network.ServerPlayerEntity;
import static io.github.extremestonegg.cobbleverse.BagLedger.*;

/** The top 27 slots are views, never storage. Only confirmed engine changes create Minecraft stacks. */
final class BagHandler extends ScreenHandler {
    static final int SIZE=27;
    static final int LOADING=0, READY=1, MAP=2, BUSY=3, FULL=4, UNKNOWN=5, REFUSED=6, OFFLINE=7, EMPTY=8;
    final Property page=addProperty(Property.create()), pages=addProperty(Property.create()), state=addProperty(Property.create());
    final GameProfile game;
    private final BagCatalog catalog;
    private final SimpleInventory view=new SimpleInventory(SIZE);
    private final BagAccess access;
    private final int[] ids=new int[SIZE];
    private int[] counts;
    private long nextRead,noticeUntil;
    private CompletableFuture<BagAccess.Snapshot> read;
    private Pending pending;
    private boolean closed;
    private record Pending(Transfer transfer,int origin,ItemStack stack,CompletableFuture<Void> result){}
    private final PlayerEntity owner;

    BagHandler(int sync,PlayerInventory inv,Integer ordinal){
        this(sync,inv,GameProfile.values()[ordinal],null);
    }
    BagHandler(int sync,PlayerInventory inv,GameProfile game,BagAccess access){
        super(Bags.TYPE,sync);
        this.game=game;this.access=access;owner=inv.player;
        catalog=access==null?null:new BagCatalog(game);
        pages.set(1);
        for(int i=0;i<SIZE;i++)addSlot(new Slot(view,i,16+i%9*18,34+i/9*18){
            @Override public boolean canInsert(ItemStack stack){return false;}
        });
        for(int i=0;i<27;i++)addSlot(new Slot(inv,i+9,16+i%9*18,112+i/9*18));
        for(int i=0;i<9;i++)addSlot(new Slot(inv,i,16+i*18,172));
    }
    @Override public boolean canUse(PlayerEntity p){return !closed&&p==owner&&p.isAlive()&&!p.isSpectator();}
    @Override public boolean canInsertIntoSlot(Slot s){return s.inventory!=view&&super.canInsertIntoSlot(s);}
    @Override public boolean canInsertIntoSlot(ItemStack stack,Slot s){
        return s.inventory!=view&&super.canInsertIntoSlot(stack,s);
    }
    @Override public ItemStack quickMove(PlayerEntity p,int index){return ItemStack.EMPTY;}

    private void paint(){
        int count=0;
        if(counts!=null)for(int id=1;id<counts.length;id++){
            var item=catalog.item(id);
            if(item!=null&&counts[id]>0)count+=Math.ceilDiv(counts[id],item.getMaxCount());
        }
        pages.set(Math.max(1,Math.ceilDiv(count,SIZE)));
        page.set(Math.clamp(page.get(),0,pages.get()-1));
        Arrays.fill(ids,0);
        int index=-page.get()*SIZE;
        if(counts!=null)for(int id=1;id<counts.length&&index<SIZE;id++){
            var item=catalog.item(id);
            if(item==null)continue;
            int max=item.getMaxCount();
            for(int left=counts[id];left>0&&index<SIZE;left-=max,index++){
                if(index<0)continue;
                ids[index]=id;
                view.setStack(index,new ItemStack(item,Math.min(left,max)));
            }
        }
        for(int i=Math.max(0,index);i<SIZE;i++)view.setStack(i,ItemStack.EMPTY);
        if(counts!=null&&System.nanoTime()>=noticeUntil)state.set(count==0?EMPTY:READY);
    }
    private void notice(int code){
        state.set(code);noticeUntil=System.nanoTime()+1_800_000_000L;
    }
    @Override public void sendContentUpdates(){
        if(access!=null&&!closed){
            if(pending!=null&&pending.result.isDone())finish();
            if(read!=null&&read.isDone()){
                int[] latest=null;
                try{
                    var snapshot=read.join();
                    if(snapshot.transfer()!=null&&!reconcile(snapshot.transfer()))state.set(OFFLINE);
                    else if((latest=snapshot.counts())==null)state.set(MAP);
                }
                catch(CompletionException ex){state.set(OFFLINE);}
                read=null;counts=latest;paint();
                nextRead=System.nanoTime()+(state.get()==OFFLINE?3_000_000_000L:850_000_000L);
            }
            if(pending==null&&read==null&&System.nanoTime()>=nextRead)read=access.read();
        }
        super.sendContentUpdates();
    }
    @Override public boolean onButtonClick(PlayerEntity player,int button){
        if(access==null||!canUse(player)||pending!=null||counts==null||(button!=0&&button!=1))return false;
        int target=page.get()+(button==0?-1:1);
        if(target<0||target>=pages.get())return false;
        page.set(target);paint();sendContentUpdates();return true;
    }

    @Override public void onSlotClick(int slot,int button,SlotActionType action,PlayerEntity player){
        boolean top=slot>=0&&slot<SIZE,quick=action==SlotActionType.QUICK_MOVE;
        // Double-click collection, hotbar swaps, cloning and drag distribution must never
        // be allowed to take or replace a projected stack via vanilla's transfer logic.
        if(closed||action==SlotActionType.PICKUP_ALL||slot>=slots.size())return;
        if(access==null&&state.get()==BUSY)return;
        if(!top&&!quick){
            if(pending!=null){syncState();return;}
            super.onSlotClick(slot,button,action,player);return;
        }
        if(access==null||!canUse(player)||pending!=null||counts==null||slot<0||button<0||button>1)return;
        if(!quick&&action!=SlotActionType.PICKUP)return;
        ItemStack cursor=getCursorStack();
        if(quick&&!cursor.isEmpty())return;
        Slot s=getSlot(slot);
        if(top&&cursor.isEmpty()){
            var from=s.getStack();
            if(from.isEmpty()||ids[slot]<1)return;
            int n=quick?Math.min(room(from),from.getCount()):button==1?(from.getCount()+1)/2:from.getCount();
            if(n==0){notice(FULL);return;}
            begin(ids[slot],-n,quick?-2:-1,from.copyWithCount(n));
        }else{
            var from=top?cursor:s.getStack();
            if(from.isEmpty())return;
            int id=catalog.id(from);
            if(id<1||counts[id]<0){notice(UNKNOWN);return;}
            if(top&&ids[slot]!=0&&ids[slot]!=id){notice(REFUSED);return;}
            int n=button==1&&!quick?1:Math.min(from.getCount(),64);
            if(counts[id]+n>999){notice(FULL);return;}
            // Reserve before leaving the server thread. Failed writes restore the same stack.
            var held=from.split(n);
            if(top)setCursorStack(from.isEmpty()?ItemStack.EMPTY:from);
            else s.markDirty();
            begin(id,n,top?-1:slot,held);
        }
    }

    private int room(ItemStack from){
        int space=0;
        for(int i=SIZE;i<slots.size();i++){
            var s=getSlot(i);var to=s.getStack();
            if(to.isEmpty()||ItemStack.areItemsAndComponentsEqual(to,from))
                space+=Math.max(0,s.getMaxItemCount(from)-to.getCount());
        }
        return space;
    }
    private void begin(int id,int delta,int origin,ItemStack stack){
        read=null; // Discard snapshots requested before this operation.
        noticeUntil=0;state.set(BUSY);
        var transfer=new Transfer(id,counts[id],delta,matching(stack),Registries.ITEM.getId(stack.getItem()).toString());
        pending=new Pending(transfer,origin,stack,access.change(transfer));
    }
    private int matching(ItemStack stack){
        int total=0;
        var inv=owner.getInventory();
        for(int i=0;i<inv.size();i++){
            var other=inv.getStack(i);
            if(ItemStack.areItemsAndComponentsEqual(stack,other))total+=other.getCount();
        }
        var cursor=getCursorStack();
        return total+(ItemStack.areItemsAndComponentsEqual(stack,cursor)?cursor.getCount():0);
    }
    private boolean activeOwner(){
        return owner.isAlive() && (!(owner instanceof ServerPlayerEntity sp)||!sp.isDisconnected());
    }
    private void deliver(Transfer t,int origin,ItemStack stack){
        if(!t.settled.compareAndSet(false,true))return;
        if(t.deliver()){
            if(!closed&&origin==-1&&merge(getCursorStack(),stack)){
                setCursorStack(stack);
            }else if(!closed&&origin>=SIZE&&merge(getSlot(origin).getStack(),stack)){
                getSlot(origin).setStack(stack);
            }else owner.getInventory().offerOrDrop(stack);
        }
        access.settled(t);
    }
    private boolean reconcile(Transfer t){
        if(t.settled.get())return true;
        if(t.decision==Decision.UNCONFIRMED||!activeOwner())return false;
        var item=catalog.item(t.id);
        if(item==null||!Registries.ITEM.getId(item).toString().equals(t.item))return false;
        int quantity=Math.abs(t.delta);
        if(quantity>item.getMaxCount())return false;
        var stack=new ItemStack(item,quantity);
        int present=matching(stack);
        // A previous server may already have paid the stack before the receipt
        // was removed. Never mint a second copy or take an unrelated item.
        if(t.deliver()&&present==t.reservedCount+quantity){
            if(t.settled.compareAndSet(false,true))access.settled(t);
            return true;
        }
        if(present!=t.reservedCount)return false;
        deliver(t,-2,stack);
        return true;
    }
    private void finish(){
        Pending op=pending;pending=null;
        var t=op.transfer;
        if(t.decision==Decision.UNCONFIRMED||!activeOwner()){
            counts=null;state.set(OFFLINE);
        }else{
            if(t.decision==Decision.ACCEPTED)counts[t.id]+=t.delta;
            else notice(REFUSED);
            deliver(t,op.origin,op.stack);
        }
        paint();nextRead=0;
    }
    private boolean merge(ItemStack target,ItemStack returned){
        if(target.isEmpty())return true;
        if(!ItemStack.areItemsAndComponentsEqual(target,returned)||target.getCount()+returned.getCount()>target.getMaxCount())return false;
        returned.increment(target.getCount());return true;
    }
    @Override public void onClosed(PlayerEntity player){
        if(closed)return;
        if(pending!=null&&pending.result.isDone())finish();
        closed=true;
        if(pending!=null){
            var op=pending;
            pending=null;
            var server=owner.getServer();
            // Never join the IO future here. Vanilla returns the current cursor now.
            // A later reply may only pay the live inventory on the server thread.
            // A disconnected player resumes via the profile receipt on next open.
            if(server!=null)op.result.thenRunAsync(()->{
                if(server.isOnThread()&&server.isRunning()&&activeOwner()&&op.transfer.decision!=Decision.UNCONFIRMED)
                    deliver(op.transfer,-2,op.stack);
            },server);
        }
        if(access!=null)access.close();
        super.onClosed(player);
    }
}
