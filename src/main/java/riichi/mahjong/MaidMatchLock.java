package riichi.mahjong;

import com.github.tartaricacid.touhoulittlemaid.api.event.InteractMaidEvent;
import com.github.tartaricacid.touhoulittlemaid.api.event.MaidTaskEnableEvent;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.inventory.container.AbstractMaidContainer;
import com.github.tartaricacid.touhoulittlemaid.item.AbstractStoreMaidItem;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/**
 * Keeps a seated maid in place for the whole match: no task change and no Smart Slab (魂符) recall
 * while a riichi game is still running at her table. Without this, the maid entity is discarded the
 * moment she is stored, leaving the match seat to be played by an invisible placeholder.
 * Installed only when Little Maid is loaded (from BoardMaid.install).
 */
final class MaidMatchLock {
    private MaidMatchLock() {}

    static void install(){NeoForge.EVENT_BUS.register(new MaidMatchLock());}

    /**
     * TLM's own recall handler (SlabClickEvent.onInteract) stores and discards the maid inside this
     * event at the default priority, and EntityMaid.mobInteract fires it on BOTH sides. So this gate
     * must cancel on both sides too, ahead of TLM: cancelling only server-side lets the client keep
     * predicting the store, which desyncs (maid vanishes client-side, slab release then spawns
     * nothing) and looks like the recall "worked" while the real maid stays stuck at the table.
     * The in-match state is read from the seat's synced IN_MATCH flag so client and server agree.
     */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void blockSlabRecall(InteractMaidEvent event){
        if(!(event.getStack().getItem() instanceof AbstractStoreMaidItem))return; // Only store-type items (魂符/照片/胶片).
        if(!(event.getMaid().getVehicle() instanceof MahjongMaidSeat seat)||!seat.isInMatch())return;
        event.setCanceled(true);
        if(event.getMaid().level() instanceof ServerLevel && event.getPlayer() instanceof ServerPlayer p)
            p.displayClientMessage(TableText.tr("message.maid_in_match"),true);
    }

    /**
     * Server gate for every task switch except the idle one (TLM skips this event when the player
     * picks 待机, which the seat tick and the pre-tick restore below then snap back). Runs
     * authoritatively from MaidTaskPackage.handle; the matching client-side GUI post is left alone
     * because task changes never discard the entity, so there is nothing to desync.
     */
    @SubscribeEvent
    public void blockTaskSwitch(MaidTaskEnableEvent event){
        EntityMaid maid=event.getEntityMaid();
        if(!(maid.level() instanceof ServerLevel l))return;
        if(BoardMaid.isMahjongTask(event.getTargetTask().getUid()))return; // Re-picking the board task is a no-op.
        if(!BoardMaid.inActiveMatch(l,maid))return;
        event.setCanceled(true);
        for(ServerPlayer p:l.getEntitiesOfClass(ServerPlayer.class,maid.getBoundingBox().inflate(8)))
            if(p.containerMenu instanceof AbstractMaidContainer c&&c.getMaid()==maid)
                p.displayClientMessage(TableText.tr("message.maid_in_match"),true);
    }

    /**
     * Undo a task switch to 待机 before the maid's brain ticks: TLM lets the idle task bypass
     * MaidTaskEnableEvent entirely, and a brain tick with the wrong task could dismount her from the
     * seat inside the same server tick the change packet landed.
     */
    @SubscribeEvent
    public void restoreTaskBeforeTick(EntityTickEvent.Pre event){
        if(!(event.getEntity() instanceof EntityMaid maid))return;
        if(BoardMaid.plays(maid))return;
        if(!(maid.level() instanceof ServerLevel l))return;
        if(BoardMaid.inActiveMatch(l,maid))BoardMaid.restoreMatchTask(maid);
    }
}
