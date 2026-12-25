package riichi.mahjong;

import com.github.tartaricacid.touhoulittlemaid.api.ILittleMaid;
import com.github.tartaricacid.touhoulittlemaid.api.LittleMaidExtension;
import com.github.tartaricacid.touhoulittlemaid.api.task.IMaidTask;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntitySit;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.task.TaskManager;
import com.mojang.datafixers.util.Pair;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.NeoForge;
import net.minecraft.world.entity.ai.behavior.Behavior;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import net.minecraft.world.entity.ai.behavior.BehaviorUtils;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import java.util.*;

/** Public Little Maid extension, plus server-owned coupling between a physical stool and its real game seat. */
@LittleMaidExtension
public final class BoardMaid implements ILittleMaid {
    private static final ResourceLocation TASK=Mahjong.id("board_games");
    private static final ResourceLocation LEGACY_TASK=Mahjong.legacyId("board_games");
    private static final String SEAT="RiichiTableStool";
    private static final String MAHJONG_JOY=Mahjong.ID+".table";
    private static final String LEGACY_JOY=Mahjong.LEGACY_ID+".table";
    private static final int RANGE=10;

    @Override public void addMaidTask(TaskManager manager){
        manager.add(new BoardTask(TASK));
        manager.add(new BoardTask(LEGACY_TASK)); // Old maid NBT and spirit items can still resolve their task.
    }

    private record BoardTask(ResourceLocation uid) implements IMaidTask {
        @Override public ResourceLocation getUid(){return uid;}
        @Override public boolean isHidden(EntityMaid maid){return LEGACY_TASK.equals(uid);}
        @Override public net.minecraft.network.chat.MutableComponent getName(){
            return net.minecraft.network.chat.Component.translatable("task."+Mahjong.ID+".board_games");
        }
        @Override public List<String> getDescription(EntityMaid maid){return List.of("task."+Mahjong.ID+".board_games.desc");}
        @Override public ItemStack getIcon(){return new ItemStack(Mahjong.TABLE_ITEM.get());}
        @Override public SoundEvent getAmbientSound(EntityMaid maid){return null;}
        @Override public boolean enableLookAndRandomWalk(EntityMaid maid){return false;}
        @Override public boolean canSitInJoy(EntityMaid maid,String type){return MAHJONG_JOY.equals(type)||LEGACY_JOY.equals(type);}
        @Override public String getMaidActionSummary(){return "Find a free stool at a Riichi Mahjong table.";}
        // TLM appends its own behaviors to both returned lists while rebuilding a maid's brain,
        // including when reading the saved task from a Smart Slab or chunk. Never share a list.
        @Override public List<Pair<Integer,BehaviorControl<? super EntityMaid>>> createBrainTasks(EntityMaid maid){
            List<Pair<Integer,BehaviorControl<? super EntityMaid>>> tasks=new ArrayList<>();
            tasks.add(Pair.of(5,new FindStool()));
            return tasks;
        }
        @Override public List<Pair<Integer,BehaviorControl<? super EntityMaid>>> createRideBrainTasks(EntityMaid maid){
            return new ArrayList<>();
        }
    }

    private record Candidate(BlockPos stool,BlockPos table) {}
    private static final class FindStool extends Behavior<EntityMaid> {
        private long nextScan;
        FindStool(){super(Map.of(MemoryModuleType.WALK_TARGET, MemoryStatus.VALUE_ABSENT),1);}
        @Override protected boolean checkExtraStartConditions(ServerLevel level,EntityMaid maid){
            if(!maid.canBrainMoving()||maid.getOwnerUUID()==null||level.getGameTime()<nextScan)return false;
            nextScan=level.getGameTime()+22+maid.getRandom().nextInt(12);return true;
        }
        @Override protected void start(ServerLevel l,EntityMaid maid,long now){
            BlockPos origin=maid.blockPosition();List<Candidate> found=new ArrayList<>();
            for(BlockPos s:BlockPos.betweenClosed(origin.offset(-RANGE,-2,-RANGE),origin.offset(RANGE,2,RANGE))){
                if(s.distToCenterSqr(maid.position())>RANGE*RANGE||!l.hasChunkAt(s)||!l.getBlockState(s).is(Mahjong.STOOL.get())||!maid.isWithinRestriction(s))continue;
                BlockPos stool=s.immutable();if(!StoolSeat.free(l,stool,maid))continue;
                for(Direction d:Direction.Plane.HORIZONTAL){
                    BlockPos table=stool.relative(d,2);if(!l.hasChunkAt(table))continue;
                    var block=l.getBlockEntity(table);
                    if(block instanceof TableEntity t&&t.canSeatMaid(l,stool,maid.getUUID()))found.add(new Candidate(stool,table));
                }
            }
            found.sort(Comparator.comparingDouble(c->c.stool.distToCenterSqr(maid.position())));
            int tested=0;
            for(var c:found){
                if(tested++>=6)break;
                Vec3 at=Vec3.atBottomCenterOf(c.stool);
                double dx=at.x-maid.getX(),dz=at.z-maid.getZ();
                if(dx*dx+dz*dz<=1.7&&Math.abs(at.y-maid.getY())<=1.15
                        &&c.table.distToCenterSqr(maid.position())>=1.70){
                    if(mount(l,maid,c))return;
                }
                var steps=new ArrayList<BlockPos>();
                for(Direction d:Direction.Plane.HORIZONTAL){
                    BlockPos step=c.stool.relative(d);
                    if(step.distSqr(c.table)>c.stool.distSqr(c.table)-1&&l.hasChunkAt(step)&&maid.isWithinRestriction(step)){
                        steps.add(step);steps.add(step.above());steps.add(step.below());
                    }
                }
                steps.sort(Comparator.comparingDouble(p->p.distToCenterSqr(maid.position())));
                for(BlockPos step:steps){
                    if(!l.getBlockState(step).getCollisionShape(l,step).isEmpty()||!l.getBlockState(step.above()).getCollisionShape(l,step.above()).isEmpty())continue;
                    var path=maid.getNavigation().createPath(step,0);
                    if(path!=null&&path.canReach()){
                        BehaviorUtils.setWalkAndLookTargetMemories(maid,step,.65f,0);return;
                    }
                }
            }
        }
    }
    static void install(){NeoForge.EVENT_BUS.addListener(BoardMaid::checkMount);MaidMatchLock.install();}
    static boolean isMahjongTask(ResourceLocation uid){return TASK.equals(uid)||LEGACY_TASK.equals(uid);}
    /** True only while this maid rides its own seat at a table whose match is still running. */
    static boolean inActiveMatch(ServerLevel l,EntityMaid maid){
        if(!(maid.getVehicle() instanceof MahjongMaidSeat seat)||!seat.isAlive())return false;
        BlockPos t=seat.getAssociatedBlockPos();
        return l.hasChunkAt(t)&&l.getBlockEntity(t) instanceof TableEntity table
            &&table.holdsMaidDuringMatch(l,maid.getUUID(),seat.getUUID());
    }
    static void restoreMatchTask(EntityMaid maid){TaskManager.findTask(TASK).ifPresent(maid::setTask);}
    static Entity createSeat(EntityType<?> type,Level level){return new MahjongMaidSeat(type,level);}
    static boolean isNativeSeat(Entity entity){return entity instanceof EntitySit;}

    private static boolean mount(ServerLevel l,EntityMaid maid,Candidate c){
        if(!maid.canBrainMoving()||!StoolSeat.free(l,c.stool,maid))return false;
        if(!(l.getBlockEntity(c.table) instanceof TableEntity table)||!table.canSeatMaid(l,c.stool,maid.getUUID()))return false;
        Vec3 pos=Vec3.atBottomCenterOf(c.stool).add(0,StoolSeat.TOP+.125,0); // EntitySit attaches at -0.125.
        EntitySit mount=new MahjongMaidSeat(l,pos,MAHJONG_JOY,c.table);
        mount.getPersistentData().putLong(SEAT,c.stool.asLong());
        double x=c.table.getX()-c.stool.getX(),z=c.table.getZ()-c.stool.getZ();
        mount.setYRot((float)Math.toDegrees(Math.atan2(-x,z)));
        if(!l.addFreshEntity(mount))return false;
        if(!maid.startRiding(mount,true)){mount.discard();return false;}
        if(!table.seatMaid(l,c.stool,maid.getUUID(),maid.getName(),mount.getUUID())){
            maid.stopRiding();mount.discard();return false;
        }
        maid.getNavigation().stop();maid.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);maid.getBrain().eraseMemory(MemoryModuleType.LOOK_TARGET);return true;
    }
    static boolean plays(EntityMaid maid){return maid.isAlive()&&(TASK.equals(maid.getTask().getUid())||LEGACY_TASK.equals(maid.getTask().getUid()));}
    static boolean hasRider(ServerLevel l,UUID seat,UUID maid){
        return l.getEntity(seat) instanceof EntitySit e&&e.isAlive()&&e.getFirstPassenger() instanceof EntityMaid m
            &&m.getUUID().equals(maid)&&plays(m);
    }
    static void releaseMount(ServerLevel l,UUID seat){
        if(l.getEntity(seat) instanceof EntitySit e&&e.getPersistentData().contains(SEAT)){
            e.ejectPassengers();e.discard();
        }
    }
    static void checkMount(EntityTickEvent.Post event){
        if(!(event.getEntity() instanceof EntitySit e)||!(e.level() instanceof ServerLevel l))return;
        var tag=e.getPersistentData();if(!tag.contains(SEAT))return;
        // A native seat marked by an older release is not a Mahjong seat. Remove the old mount,
        // not its passenger, and leave Little Maid's own tables and unmarked seats alone.
        if(!(e instanceof MahjongMaidSeat)){releaseMount(l,e.getUUID());return;}
        BlockPos p=BlockPos.of(tag.getLong(SEAT)),t=e.getAssociatedBlockPos();
        if(!l.hasChunkAt(p)||!l.hasChunkAt(t))return;
        var block=l.getBlockEntity(t);
        if(l.getBlockState(p).is(Mahjong.STOOL.get())&&e.getFirstPassenger() instanceof EntityMaid maid
            &&plays(maid)&&block instanceof TableEntity table&&table.ownsMaidSeat(l,maid.getUUID(),e.getUUID()))return;
        if(block instanceof TableEntity table)table.maidLeft(l,e.getUUID());
        releaseMount(l,e.getUUID());
    }
}
