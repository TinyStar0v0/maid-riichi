package riichi.mahjong;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.gui.Font;
import riichi.mahjong.rules.TableFootprint;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;

final class WorldTableRenderer implements BlockEntityRenderer<TableEntity> {
    private static final RenderType MESH=RenderType.entityCutoutNoCull(BoardMesh.ATLAS);
    private static final RenderType TSUMOGIRI_MESH=RenderType.entityCutoutNoCull(BoardMesh.TSUMOGIRI_ATLAS);
    private final Font font;
    WorldTableRenderer(BlockEntityRendererProvider.Context context){font=context.getFont();}
    @Override public boolean shouldRenderOffScreen(TableEntity t){return true;}
    @Override public int getViewDistance(){return 16;}
    @Override public void render(TableEntity table,float partial,PoseStack poses,MultiBufferSource buffers,int light,int overlay){
        if(!table.full())return;
        var state=WorldTableClient.snapshot(table.getBlockPos());if(state==null)return;
        TableScene scene=state.scene();
        if(scene==null)return;
        poses.pushPose();poses.translate(.5,TableFootprint.PLAY_HEIGHT,.5);
        var focus=WorldTableClient.renderFocus(table.getBlockPos(),scene);
        double pulse=.5+.5*Math.sin(System.nanoTime()/115_000_000.0);
        int dragging=WorldTableClient.dragging(table.getBlockPos());
        BoardMesh.render(poses.last(),buffers.getBuffer(MESH),scene,focus,dragging,light,pulse,false);
        if(!scene.tintedDiscards.isEmpty())
            BoardMesh.render(poses.last(),buffers.getBuffer(TSUMOGIRI_MESH),scene,focus,dragging,light,pulse,true);
        for(var plate:scene.plates){
            var p=plate.at();
            poses.pushPose();poses.translate(p.x(),p.y(),p.z());
            poses.mulPose(Axis.YP.rotationDegrees(90f*plate.side()));
            if(!plate.upright())poses.mulPose(Axis.XP.rotationDegrees(90));
            draw(plate.label(),plate.color(),plate.scale(),plate.maxWidth(),plate.background(),plate.upright(),poses,buffers);
            poses.popPose();
        }
        poses.popPose();
    }
    private void draw(String text,int color,double desired,double maxWidth,int background,boolean upright,PoseStack poses,MultiBufferSource buffers){
        int width=font.width(text);
        float scale=(float)Math.min(desired,maxWidth/Math.max(1,width));
        poses.scale(scale,upright?-scale:scale,scale);
        font.drawInBatch(text,-width/2f,-4.0f,color,false,poses.last().pose(),buffers,Font.DisplayMode.NORMAL,background,LightTexture.FULL_BRIGHT);
    }
}
