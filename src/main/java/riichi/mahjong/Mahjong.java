package riichi.mahjong;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.*;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(Mahjong.ID)
public final class Mahjong {
    public static final String ID="maid_riichi";
    static final String LEGACY_ID="riichi_mahjong";
    private static final DeferredRegister.Blocks BLOCKS=DeferredRegister.createBlocks(ID);
    private static final DeferredRegister.Items ITEMS=DeferredRegister.createItems(ID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES=DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE,ID);
    private static final DeferredRegister<EntityType<?>> VEHICLES=DeferredRegister.create(Registries.ENTITY_TYPE,ID);
    static final Supplier<EntityType<StoolSeat>> STOOL_SEAT=VEHICLES.register("stool_seat",()->EntityType.Builder
        .<StoolSeat>of(StoolSeat::new,MobCategory.MISC).sized(.25f,.08f).ridingOffset(0).noSave().noSummon()
        .clientTrackingRange(5).updateInterval(20).build(id("stool_seat").toString()));
    static final Supplier<EntityType<Entity>> MAID_SEAT=VEHICLES.register("mahjong_maid_seat",()->EntityType.Builder
        .<Entity>of(MaidSupport::createSeat,MobCategory.MISC).sized(.5f,.1f).ridingOffset(-.25f).noSummon()
        .clientTrackingRange(10).build(id("mahjong_maid_seat").toString()));
    private static final DeferredRegister<CreativeModeTab> TABS=DeferredRegister.create(Registries.CREATIVE_MODE_TAB,ID);
    static final Supplier<TableBlock> TABLE=BLOCKS.register("mahjong_table",()->new TableBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GREEN).strength(2f).sound(SoundType.WOOD).noOcclusion().pushReaction(PushReaction.BLOCK)));
    static final Supplier<TableStool> STOOL=BLOCKS.register("table_stool",()->new TableStool(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GREEN).strength(1.5f).sound(SoundType.WOOD).noOcclusion()));
    static final Supplier<BlockItem> STOOL_ITEM=ITEMS.register("table_stool",()->new BlockItem(STOOL.get(),new Item.Properties()));
    static final Supplier<BlockItem> TABLE_ITEM=ITEMS.register("mahjong_table",()->new BlockItem(TABLE.get(),new Item.Properties()));
    static final Supplier<Item> WRENCH=ITEMS.register("debug_wrench",()->new Item(new Item.Properties().stacksTo(1)));
    static final Supplier<BlockEntityType<TableEntity>> TABLE_ENTITY=ENTITIES.register("mahjong_table",()->BlockEntityType.Builder.of(TableEntity::new,TABLE.get()).build(null));
    static {TABS.register("mahjong",()->CreativeModeTab.builder().title(Component.translatable("itemGroup."+ID)).icon(()->new ItemStack(TABLE_ITEM.get())).displayItems((params,out)->{out.accept(TABLE_ITEM.get());out.accept(STOOL_ITEM.get());out.accept(WRENCH.get());}).build());}
    private static <T> void aliases(DeferredRegister<T> registry,String... paths){
        for(String path:paths)registry.addAlias(legacyId(path),id(path));
    }
    public Mahjong(IEventBus bus){
        TableAudioFiles.prepare();
        // Canonical registrations use the new namespace; old save IDs resolve to the same objects.
        aliases(BLOCKS,"mahjong_table","table_stool");
        aliases(ITEMS,"mahjong_table","table_stool","debug_wrench");
        aliases(ENTITIES,"mahjong_table");
        aliases(VEHICLES,"stool_seat","mahjong_maid_seat");
        aliases(TABS,"mahjong");
        BLOCKS.register(bus);ITEMS.register(bus);ENTITIES.register(bus);VEHICLES.register(bus);TABS.register(bus);bus.addListener(Wire::register);MaidSupport.install();NeoForge.EVENT_BUS.addListener(TableBlock::wrenchEnd);}
    static ResourceLocation legacyId(String path){return ResourceLocation.fromNamespaceAndPath(LEGACY_ID,path);}
    static ResourceLocation id(String path){return ResourceLocation.fromNamespaceAndPath(ID,path);}
}
