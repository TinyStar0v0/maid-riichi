package riichi.mahjong;

import com.github.tartaricacid.touhoulittlemaid.entity.item.EntitySit;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Native-compatible seat with an active Mahjong match's lifetime instead of the work/rest schedule. */
final class MahjongMaidSeat extends EntitySit {
    // Synced so the client can mirror the server's "mid-match" gate in MaidMatchLock and avoid the
    // recall desync (server blocks the store while the client still predicts it -> ghost maid).
    private static final EntityDataAccessor<Boolean> IN_MATCH =
            SynchedEntityData.defineId(MahjongMaidSeat.class, EntityDataSerializers.BOOLEAN);
    private BlockPos table=BlockPos.ZERO;

    MahjongMaidSeat(EntityType<?> type,Level level){super(type,level);}

    MahjongMaidSeat(ServerLevel level,Vec3 pos,String joy,BlockPos table){
        this(Mahjong.MAID_SEAT.get(),level);
        setPos(pos);setJoyType(joy);this.table=table.immutable();
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder){
        super.defineSynchedData(builder);
        builder.define(IN_MATCH,false);
    }

    boolean isInMatch(){return entityData.get(IN_MATCH);}

    @Override public BlockPos getAssociatedBlockPos(){return table;}

    @Override public void tick(){
        if(level() instanceof ServerLevel level){
            if(getFirstPassenger() instanceof EntityMaid maid){
                if(!level.hasChunkAt(table))return; // Do not unseat the maid just because an adjacent chunk is temporarily unloaded.
                if(level.getBlockEntity(table) instanceof TableEntity game
                        &&game.holdsMaidDuringMatch(level,maid.getUUID(),getUUID())){
                    // Idle ("待机") can slip past MaidTaskEnableEvent, so the task may already have changed
                    // while a match at this table is still running. Restore it and keep the seat occupied,
                    // instead of leaving an invisible placeholder to play on.
                    if(!BoardMaid.plays(maid))BoardMaid.restoreMatchTask(maid);
                    if(!entityData.get(IN_MATCH))entityData.set(IN_MATCH,true);
                    // The parent seat ticks its work/rest auto-dismount here. Pause only for this valid match.
                    checkBelowWorld();maid.setYRot(getYRot());maid.setYHeadRot(getYRot());return;
                }
            }
            // Server-only: never touch IN_MATCH on the client, its value comes from the sync above.
            if(entityData.get(IN_MATCH))entityData.set(IN_MATCH,false);
        }
        super.tick(); // Idle stools retain the normal schedule. BoardMaid still handles explicit exit/cleanup.
    }

    @Override protected void readAdditionalSaveData(CompoundTag data){
        super.readAdditionalSaveData(data);table=BlockPos.of(data.getLong("RiichiTable"));
    }
    @Override protected void addAdditionalSaveData(CompoundTag data){
        super.addAdditionalSaveData(data);data.putLong("RiichiTable",table.asLong());
    }
}
