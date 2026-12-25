package riichi.mahjong;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import riichi.mahjong.rules.BoardGeometry.*;
import static riichi.mahjong.TableScene.*;

/** In-world cuboids, rendered by the same geometry that performs the tabletop ray test. */
final class BoardMesh {
    static final ResourceLocation ATLAS=Mahjong.id("textures/gui/table_scene.png");
    static final ResourceLocation TSUMOGIRI_ATLAS=Mahjong.id("textures/gui/table_tsumogiri.png");
    private static final int[][] SIDES={{4,6,7,5},{2,0,1,3},{6,2,3,7},{5,1,0,4},{4,0,2,6},{7,3,1,5}};
    private static final V[] NORMAL={new V(0,1,0),new V(0,-1,0),new V(0,0,1),new V(0,0,-1),new V(-1,0,0),new V(1,0,0)};
    private static final int[] SHADE={255,130,245,199,190,217};
    static void render(PoseStack.Pose p,VertexConsumer v,TableScene scene,TableScene.Hit focus,int dragging,int light,double pulse,boolean tintedPass){
        for(Box box:tintedPass?scene.tintedDiscards:scene.boxes){
            V[] points=new V[8];for(int i=0;i<8;i++)points[i]=box.vertex(i&1,(i>>>2)&1,(i>>>1)&1);
            boolean dim=scene.dimmed.contains(box);
            boolean active=!dim&&(focus!=null&&(focus.button()!=null?scene.buttonHits.get(box)==focus.button():box.hand()>=0&&box.hand()==focus.hand()))||box.hand()>=0&&box.hand()==dragging;
            boolean alert=box.face()==RED&&scene.alerts.contains(box);
            // Use the recolored atlas only on the top face; the model and its ray box are shared.
            int first=!tintedPass&&scene.tintedDiscards.contains(box)?1:0;
            for(int f=first;f<(tintedPass?1:6);f++){
                int id=box.face();boolean tile=id<38;
                if(tile){
                    if(box.standing())id=f==2?(id<0?37:id):f==3?37:f==1?GREEN:WHITE;
                    else id=f==0?(id<0?37:id):f==1?GREEN:WHITE;
                }
                boolean symbol=tile&&box.face()>=0&&(box.standing()?f==2:f==0);
                float inset=tile?1.8f:.7f, u=(id%8*48+inset)/384f,w=(id/8*64+inset)/384f;
                float ur=u+(48-2*inset)/384f,wr=w+(64-2*inset)/384f;
                int c=SHADE[f],r,g,b;
                if(dim){r=g=b=(int)(c*0.5);} // Uniform grey: this tile cannot be discarded to declare riichi.
                else{r=active||alert?255:c;g=active?217:alert?(int)(195+60*pulse):c;b=active?131:alert?(int)(154+101*pulse):c;}
                V n=riichi.mahjong.rules.BoardGeometry.rot(NORMAL[f],box.rotation());int[] s=SIDES[f];
                // UVs are fixed to the tile's quad; only the box's seat/riichi rotation affects the face.
                int lit=alert||symbol?0xf000f0:light;
                vertex(v,p,points[s[0]],n,u,w,r,g,b,lit);
                vertex(v,p,points[s[1]],n,u,wr,r,g,b,lit);
                vertex(v,p,points[s[2]],n,ur,wr,r,g,b,lit);
                vertex(v,p,points[s[3]],n,ur,w,r,g,b,lit);
            }
        }
    }
    private static void vertex(VertexConsumer v,PoseStack.Pose m,V p,V n,float u,float w,int r,int g,int b,int light){
        v.addVertex(m,(float)p.x(),(float)p.y(),(float)p.z()).setColor(r,g,b,255).setUv(u,w).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(m,(float)n.x(),(float)n.y(),(float)n.z());
    }
}
