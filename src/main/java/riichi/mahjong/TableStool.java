package riichi.mahjong;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Footstool reuses the previous square four-legged model at 5/8 width and 15/16 height. */
final class TableStool extends Block {
    private static final VoxelShape PROFILE=Shapes.or(
        scaled(0,14,0,16,16,16),scaled(1,12,1,15,14,15),
        scaled(1,0,1,4,12,4),scaled(1,0,12,4,12,15),
        scaled(12,0,1,15,12,4),scaled(12,0,12,15,12,15));
    private static VoxelShape scaled(double x,double y,double z,double X,double Y,double Z){
        return box(3+x*.625,y*StoolSeat.TOP,3+z*.625,3+X*.625,Y*StoolSeat.TOP,3+Z*.625);
    }
    TableStool(Properties props){super(props);}
    @Override protected InteractionResult useWithoutItem(BlockState state,Level level,BlockPos pos,Player player,BlockHitResult hit){
        if(player.isSpectator()||player.isShiftKeyDown()||player.isPassenger()||!player.getMainHandItem().isEmpty()||!player.getOffhandItem().isEmpty())
            return InteractionResult.PASS;
        if(player instanceof ServerPlayer p&&!StoolSeat.sit(p.serverLevel(),pos,p)){
            p.displayClientMessage(Component.translatable("message."+Mahjong.ID+".stool_unavailable"),true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
    @Override protected VoxelShape getShape(BlockState s,BlockGetter level,BlockPos p,CollisionContext ctx){return PROFILE;}
    @Override protected VoxelShape getCollisionShape(BlockState s,BlockGetter level,BlockPos p,CollisionContext ctx){return PROFILE;}
}
