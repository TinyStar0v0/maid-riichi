package riichi.mahjong;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;
import riichi.mahjong.rules.TableFootprint;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

final class TableBlock extends Block implements EntityBlock {
    static final IntegerProperty PART=IntegerProperty.create("part",0,9);
    private static final VoxelShape SLAB=box(0,TableFootprint.SKIRT_TOP,0,16,TableFootprint.TABLE_TOP,16);
    private static final VoxelShape LEGACY=Shapes.or(box(0,14,0,16,16,16),box(1,12,1,15,14,15),box(1,0,1,4,12,4),box(1,0,12,4,12,15),box(12,0,1,15,12,4),box(12,0,12,15,12,15));
    private static final VoxelShape[] SHAPES=new VoxelShape[10];
    static {
        SHAPES[0]=LEGACY;
        for(int id=1;id<=9;id++){
            int x=TableFootprint.x(id),z=TableFootprint.z(id);
            VoxelShape s=Shapes.or(SLAB,box(x<0?1:0,TableFootprint.LEG_TOP,z<0?1:0,x>0?15:16,TableFootprint.SKIRT_TOP,z>0?15:16));
            if(x!=0&&z!=0)s=Shapes.or(s,box(x<0?3:9,0,z<0?3:9,x<0?7:13,TableFootprint.LEG_TOP,z<0?7:13));
            SHAPES[id]=s;
        }
    }
    // Removal is synchronous; suppress recursive teardown performed by the same level operation.
    private static final ThreadLocal<Boolean> REMOVING=ThreadLocal.withInitial(()->false);
    TableBlock(BlockBehaviour.Properties props){super(props);registerDefaultState(stateDefinition.any().setValue(PART,0));}
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b){b.add(PART);}
    static boolean core(BlockState s){int part=s.getValue(PART);return part==0||part==TableFootprint.CORE;}
    static BlockPos anchor(BlockPos pos,BlockState s){int n=s.getValue(PART);return n==0?pos:pos.offset(-TableFootprint.x(n),0,-TableFootprint.z(n));}
    private static BlockPos cell(BlockPos pos,int n){return pos.offset(TableFootprint.x(n),0,TableFootprint.z(n));}
    @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state){return core(state)?new TableEntity(pos,state):null;}
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level,BlockState state,BlockEntityType<T> type){return !level.isClientSide&&core(state)&&type==Mahjong.TABLE_ENTITY.get()?(l,p,s,e)->((TableEntity)e).tick((ServerLevel)l):null;}
    @Override protected VoxelShape getShape(BlockState s,BlockGetter l,BlockPos p,CollisionContext c){return SHAPES[s.getValue(PART)];}
    @Override protected VoxelShape getCollisionShape(BlockState s,BlockGetter l,BlockPos p,CollisionContext c){return SHAPES[s.getValue(PART)];}
    @Override public BlockState getStateForPlacement(BlockPlaceContext ctx){
        Level level=ctx.getLevel();BlockPos middle=ctx.getClickedPos();Player player=ctx.getPlayer();
        for(int i=1;i<=9;i++){
            BlockPos p=cell(middle,i);BlockState candidate=defaultBlockState().setValue(PART,i);
            boolean ok=level.isInWorldBounds(p)&&level.getWorldBorder().isWithinBounds(p)&&level.hasChunkAt(p)
                &&(i==TableFootprint.CORE?level.getBlockState(p).canBeReplaced(ctx):level.getBlockState(p).isAir())
                &&level.isUnobstructed(candidate,p,CollisionContext.empty());
            // The raised top occupies the first sixteenth of the space above the footprint.
            if(ok){
                BlockPos above=p.above();
                ok=level.isInWorldBounds(above)&&level.getBlockState(above).getCollisionShape(level,above).min(net.minecraft.core.Direction.Axis.Y)>=TableFootprint.TABLE_HEIGHT-1;
            }
            if(ok&&player!=null)ok=level.mayInteract(player,p)&&player.mayUseItemAt(p,ctx.getClickedFace(),ctx.getItemInHand());
            if(!ok){if(player instanceof ServerPlayer sp)sp.displayClientMessage(TableText.tr("message.placement_space"),true); return null;}
        }
        return defaultBlockState().setValue(PART,TableFootprint.CORE);
    }
    @Override public void setPlacedBy(Level level,BlockPos pos,BlockState state,LivingEntity by,ItemStack stack){
        super.setPlacedBy(level,pos,state,by,stack);
        if(level instanceof ServerLevel&&state.getValue(PART)==TableFootprint.CORE){
            // All nine cells are checked before any write. Synchronize each cell without intervening neighbor-shape callbacks.
            for(int i=1;i<=9;i++)if(i!=TableFootprint.CORE)level.setBlock(cell(pos,i),state.setValue(PART,i),Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE);
            if(by instanceof ServerPlayer player&&level.getBlockEntity(pos) instanceof TableEntity table)table.owner(player.getUUID());
            for(int i=1;i<=9;i++)level.updateNeighborsAt(cell(pos,i),this);
        }
    }
    // RightClickBlock also fires for a held tool while sneaking, when the block's normal use can be skipped.
    static void wrenchEnd(PlayerInteractEvent.RightClickBlock event){
        Player p=event.getEntity();Level level=event.getLevel();BlockPos pos=event.getPos();
        if(p.isSpectator()||!p.isShiftKeyDown()||(!p.getMainHandItem().is(Mahjong.WRENCH.get())&&!p.getOffhandItem().is(Mahjong.WRENCH.get())))return;
        if(!level.hasChunkAt(pos)||!level.mayInteract(p,pos))return;
        BlockState state=level.getBlockState(pos);
        if(!state.is(Mahjong.TABLE.get()))return;
        if(p instanceof ServerPlayer sp&&level.getBlockEntity(anchor(pos,state)) instanceof TableEntity table)table.forceEnd(sp);
        event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));event.setCanceled(true);
    }
    @Override protected InteractionResult useWithoutItem(BlockState state,Level level,BlockPos pos,Player user,BlockHitResult hit){
        if(user instanceof ServerPlayer p&&level.getBlockEntity(anchor(pos,state)) instanceof TableEntity t)t.open(p,p.getOffhandItem().is(Mahjong.WRENCH.get()));
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
    @Override protected ItemInteractionResult useItemOn(ItemStack held,BlockState state,Level level,BlockPos pos,Player user,InteractionHand hand,BlockHitResult hit){
        if(held.is(Mahjong.WRENCH.get())){if(user instanceof ServerPlayer p&&level.getBlockEntity(anchor(pos,state)) instanceof TableEntity t)t.open(p,true);return ItemInteractionResult.sidedSuccess(level.isClientSide);}
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }
    @Override protected void onRemove(BlockState old,Level level,BlockPos pos,BlockState state,boolean moving){
        if(!old.is(state.getBlock())&&level instanceof ServerLevel l){
            int part=old.getValue(PART);
            if(core(old)&&level.getBlockEntity(pos) instanceof TableEntity t)t.remove(l);
            if(part!=0&&!REMOVING.get()){
                BlockPos middle=anchor(pos,old);
                REMOVING.set(true);
                try {
                    for(int i=1;i<=9;i++){
                        BlockPos p=cell(middle,i);if(p.equals(pos))continue;
                        BlockState neighbor=level.getBlockState(p);
                        if(neighbor.is(this)&&neighbor.getValue(PART)==i)level.removeBlock(p,false);
                    }
                } finally {REMOVING.remove();}
            }
        }
        super.onRemove(old,level,pos,state,moving);
    }
}
