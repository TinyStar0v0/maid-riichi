package riichi.mahjong;

import java.util.ArrayList;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import riichi.mahjong.rules.HudPlacement;
import riichi.mahjong.rules.HudPlacement.Bounds;
import static riichi.mahjong.ClientTableText.t;
import static riichi.mahjong.TableText.tr;
import static riichi.mahjong.rules.HudPlacement.MIN_SIZE;
import static riichi.mahjong.rules.HudPlacement.MAX_SIZE;

/** Drag and resize preview panels; only Save changes the actual layout. */
final class HudLayoutScreen extends Screen {
    private HudPreferences.Layout draft=HudPreferences.get();
    private Bounds score,status;
    private int held; // 0 none, 1 scores, 2 status
    private boolean scoreOnTop;
    private double grabX,grabY;
    private boolean saveFailed;
    HudLayoutScreen(){super(tr("hud.layout.title"));}

    @Override protected void init(){
        held=0;
        int sliderW=Math.min(146,(width-18)/2),sliderX=(width-2*sliderW-6)/2;
        var scores=addRenderableWidget(new SizeSlider(true,sliderX,height-61,sliderW));
        var state=addRenderableWidget(new SizeSlider(false,sliderX+sliderW+6,height-61,sliderW));
        int w=Math.min(108,(width-24)/3),left=(width-w*3-8)/2,y=height-26;
        addRenderableWidget(Button.builder(tr("hud.layout.reset"),b->{
            draft=HudPreferences.DEFAULT;held=0;saveFailed=false;
            scores.syncFromDraft();state.syncFromDraft();
        })
            .bounds(left,y,w,20).build());
        addRenderableWidget(Button.builder(tr("hud.layout.cancel"),b->onClose()).bounds(left+w+4,y,w,20).build());
        addRenderableWidget(Button.builder(tr("hud.layout.save"),b->{
            if(HudPreferences.save(draft))onClose();else saveFailed=true;
        }).bounds(left+2*(w+4),y,w,20).build());
    }
    private final class SizeSlider extends AbstractSliderButton {
        private final boolean scoreboard;
        SizeSlider(boolean scoreboard,int x,int y,int width){
            super(x,y,width,20,Component.empty(),0);
            this.scoreboard=scoreboard;
            syncFromDraft();
        }
        void syncFromDraft(){
            value=(draft.size(scoreboard)-MIN_SIZE)/(double)(MAX_SIZE-MIN_SIZE);
            updateMessage();
        }
        private int percent(){return HudPlacement.sizePercent((int)Math.round(MIN_SIZE+value*(MAX_SIZE-MIN_SIZE)));}
        @Override protected void updateMessage(){
            setMessage(tr(scoreboard?"hud.layout.score_size":"hud.layout.status_size",percent()));
        }
        @Override protected void applyValue(){
            draft=draft.resized(scoreboard,percent());saveFailed=false;
        }
    }
    @Override public boolean isPauseScreen(){return false;}
    @Override protected void renderBlurredBackground(float partialTick){
        // The layout preview needs the world to stay sharp. Keep the tinted overlay below.
    }
    @Override public void render(GuiGraphics g,int mouseX,int mouseY,float delta){
        g.fill(0,0,width,height,0x80232927);
        var labels=new ArrayList<String>(4);
        for(int i=0;i<4;i++){
            String seat=TableText.namedSeat(i,Component.literal("Player"+(i+1))).getString();
            labels.add(t("format.hud_seat_points",seat,t("format.points",25000)));
        }
        var scorePanel=TableHud.scorePanel(g,font,new TableHud.Score(t("format.round",ClientTableText.wind(0),1,0),labels,new int[]{21,31}),draft.scoreSize());
        var statusPanel=TableHud.statusPanel(g,font,t("hud.layout.status_preview"),new int[]{13*8+3,31*8+2},"",draft.statusSize());
        score=scorePanel.bounds(g,draft);status=statusPanel.bounds(g,draft);
        if(scoreOnTop){paint(g,statusPanel,status);paint(g,scorePanel,score);}
        else{paint(g,scorePanel,score);paint(g,statusPanel,status);}
        // Controls are drawn and receive input above both previews.
        g.drawCenteredString(font,title,width/2,12,0xfff4eedf);
        g.drawCenteredString(font,tr(saveFailed?"hud.layout.save_failed":"hud.layout.hint"),width/2,height-39,saveFailed?0xffff7777:0xffeeeeee);
        super.render(g,mouseX,mouseY,delta);
    }
    private void paint(GuiGraphics g,TableHud.Panel panel,Bounds at){
        boolean selected=panel.score()?held==1:held==2;
        g.fill(at.x()-1,at.y()-1,at.x()+at.width()+1,at.y()+at.height()+1,selected?0xffffd47e:0xff729886);
        panel.paint(g,font,at);
    }
    @Override public boolean mouseClicked(double x,double y,int button){
        if(super.mouseClicked(x,y,button))return true;
        if(button!=0||score==null||status==null)return false;
        boolean a=score.contains(x,y),b=status.contains(x,y);
        if(!a&&!b)return false;
        held=a&&(!b||scoreOnTop)?1:2;
        scoreOnTop=held==1;
        var box=scoreOnTop?score:status;
        grabX=x-box.x();grabY=y-box.y();
        setFocused(null);
        return true;
    }
    @Override public boolean mouseDragged(double x,double y,int button,double dx,double dy){
        if(button!=0||held==0)return super.mouseDragged(x,y,button,dx,dy);
        var box=held==1?score:status;
        var anchor=HudPlacement.drag(held==1?draft.score():draft.status(),width,height,box.width(),box.height(),x-grabX,y-grabY);
        draft=draft.moved(held==1,anchor);
        saveFailed=false;
        return true;
    }
    @Override public boolean mouseReleased(double x,double y,int button){
        if(button==0&&held!=0){held=0;return true;}
        return super.mouseReleased(x,y,button);
    }
}
