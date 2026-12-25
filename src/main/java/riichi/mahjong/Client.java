package riichi.mahjong;
import net.neoforged.api.distmarker.Dist;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;

@Mod(value=Mahjong.ID,dist=Dist.CLIENT)
public final class Client {
    public Client(IEventBus bus){bus.addListener(this::setup);bus.addListener(this::renderers);bus.addListener(this::keys);bus.addListener(this::gui);bus.addListener(LocalTableAudio::register);}
    private void setup(FMLClientSetupEvent event){event.enqueueWork(()->{
        Wire.render=WorldTableClient::receive;
        Wire.audio=TableAudioClient::cue;
        NeoForge.EVENT_BUS.addListener(WorldTableClient::tick);
        NeoForge.EVENT_BUS.addListener(WorldTableClient::mouse);
    });}
    private void renderers(EntityRenderersEvent.RegisterRenderers e){e.registerBlockEntityRenderer(Mahjong.TABLE_ENTITY.get(),WorldTableRenderer::new);e.registerEntityRenderer(Mahjong.STOOL_SEAT.get(),NoopRenderer::new);e.registerEntityRenderer(Mahjong.MAID_SEAT.get(),NoopRenderer::new);}
    private void gui(RegisterGuiLayersEvent e){e.registerAbove(VanillaGuiLayers.HOTBAR,Mahjong.id("table_status"),TableHud::render);}
    private void keys(RegisterKeyMappingsEvent e){e.register(WorldTableClient.FUNCTIONS);e.register(WorldTableClient.HUD_LAYOUT);}
}
