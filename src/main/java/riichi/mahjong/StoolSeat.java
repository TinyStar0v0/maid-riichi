package riichi.mahjong;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** A temporary mount for real players. Maid seats remain native TLM EntitySit instances. */
final class StoolSeat extends Entity {
    static final double TOP=riichi.mahjong.rules.TableFootprint.STOOL_HEIGHT;

    StoolSeat(EntityType<?> type,Level level){super(type,level);setNoGravity(true);}

    static boolean sit(ServerLevel level,BlockPos pos,LivingEntity rider){
        if(!rider.isAlive()||rider.isPassenger()||rider.isVehicle()||!level.getBlockState(pos).is(Mahjong.STOOL.get())
                ||!free(level,pos,rider))return false;
        var seat=new StoolSeat(Mahjong.STOOL_SEAT.get(),level);
        seat.setPos(Vec3.atBottomCenterOf(pos).add(0,TOP,0));
        if(!level.addFreshEntity(seat))return false;
        if(rider.startRiding(seat,true)){rider.fallDistance=0;return true;}
        seat.discard();return false;
    }

    static boolean free(ServerLevel level,BlockPos pos,LivingEntity rider){
        double x=pos.getX()+.5,y=pos.getY()+TOP,z=pos.getZ()+.5;
        AABB headroom=new AABB(x-.30,y+.001,z-.30,x+.30,y+rider.getDimensions(Pose.STANDING).height(),z+.30);
        AABB occupied=new AABB(x-.31,y-.15,z-.31,x+.31,y+1.85,z+.31);
        return level.noCollision(rider,headroom)&&level.getEntities(rider,occupied,e->e.isAlive()&&
                (e instanceof LivingEntity||e instanceof StoolSeat||MaidSupport.isNativeSeat(e))).isEmpty();
    }

    @Override public void tick(){
        super.tick();
        if(!level().isClientSide&&(!isVehicle()||!level().getBlockState(blockPosition()).is(Mahjong.STOOL.get())
                ||getFirstPassenger()==null||!getFirstPassenger().isAlive())){
            ejectPassengers();discard();
        }
    }

    @Override public Vec3 getDismountLocationForPassenger(LivingEntity rider){
        BlockPos pos=blockPosition();
        var dims=rider.getDimensions(Pose.STANDING);
        // Try the stool top first. Move sideways only if room above it has become obstructed.
        Vec3 above=Vec3.atBottomCenterOf(pos).add(0,TOP+.001,0);
        if(level().noCollision(rider,dims.makeBoundingBox(above)))return above;
        for(Direction dir:Direction.Plane.HORIZONTAL){
            BlockPos side=pos.relative(dir);
            if(!level().hasChunkAt(side)||!level().getWorldBorder().isWithinBounds(side))continue;
            Vec3 at=Vec3.atBottomCenterOf(side);
            if(level().noCollision(rider,dims.makeBoundingBox(at)))return at;
        }
        return super.getDismountLocationForPassenger(rider);
    }
    @Override protected Vec3 getPassengerAttachmentPoint(Entity passenger,EntityDimensions dimensions,float scale){return Vec3.ZERO;}
    @Override public void move(MoverType type,Vec3 delta){}
    @Override public boolean hurt(DamageSource source,float amount){return false;}
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder){}
    @Override protected void readAdditionalSaveData(CompoundTag data){}
    @Override protected void addAdditionalSaveData(CompoundTag data){}
}
