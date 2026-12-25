package riichi.mahjong;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import riichi.mahjong.rules.BotDifficulty;
import static riichi.mahjong.ClientTableText.t;
import static riichi.mahjong.TableText.tr;

/**
 * Read-only rule sheet for anyone seated or standing near the table (sneak + empty-handed right
 * click). Non-OP players can see the same rule numbers the manager configured; no editing, no
 * server round-trip—every value comes from the view snapshot already synced to nearby clients.
 */
final class RulesScreen extends Screen {
    private static final int W=300,H=190,WHITE=0xfff7eedc,PALE=0xffb6cfbf,GOLD=0xffe4c17c,INK=0xff0f1f1b,BRONZE=0xff7d6444,FELT=0xff163a30;
    private static final String[] MATCH={"rules.east_only","rules.hanchan","rules.full_match"};
    private final int[] rules;
    private final boolean privacy;
    private final BotDifficulty difficulty;
    private final boolean maidLoaded;

    RulesScreen(CompoundTag d){
        super(tr("rules.view_title"));
        rules=d.getIntArray("rules");
        privacy=d.getBoolean("privacy");
        difficulty=BotDifficulty.fromId(d.getInt("botDifficulty"));
        maidLoaded=d.getBoolean("maidLoaded");
    }

    @Override public boolean isPauseScreen(){return false;}
    @Override protected void renderBlurredBackground(float partialTick){
        // Same treatment as the other table overlays: dim, never blur the world.
    }
    private static void panel(GuiGraphics g,int x,int y,int w,int h,int fill,int border){g.fill(x,y,x+w,y+h,border);g.fill(x+1,y+1,x+w-1,y+h-1,fill);}

    @Override public void render(GuiGraphics g,int mouseX,int mouseY,float partial){
        super.render(g,mouseX,mouseY,partial);
        float scale=Math.min(1f,Math.min((width-8f)/W,(height-8f)/H));
        int left=(int)((width-W*scale)/2),top=(int)((height-H*scale)/2);
        var pose=g.pose();pose.pushPose();pose.translate(left,top,0);pose.scale(scale,scale,1);
        panel(g,0,0,W,H,INK,BRONZE);
        panel(g,5,5,W-10,H-10,FELT,0xff315f4e);
        g.drawString(font,title.getString(),14,12,GOLD,false);
        if(rules.length<6){
            g.drawCenteredString(font,t("rules.view_unavailable"),W/2,H/2-4,WHITE);
        }else{
            String[] rows={
                t("rules.players")+":  "+t(rules[0]==3?"mode.sanma":"mode.yonma"),
                t("rules.match")+":  "+t(MATCH[Math.max(0,Math.min(2,rules[1]))]),
                t("rules.reds")+":  "+t("rules.tile_count",rules[2]),
                t("rules.minimum")+":  "+t("rules.han",rules[3]),
                t("rules.points")+":  "+t("format.points",rules[4]),
                t("rules.timer")+":  "+t("rules.seconds",rules[5]),
                t("rules.privacy")+":  "+t(privacy?"rules.privacy_on":"rules.privacy_off"),
            };
            int y=34;
            for(String row:rows){g.drawString(font,row,22,y,PALE,false);y+=17;}
            if(!maidLoaded)g.drawString(font,t("rules.bot_difficulty")+":  "+t("difficulty."+difficulty.key),22,y,PALE,false);
        }
        pose.popPose();
    }

    @Override public boolean mouseClicked(double mouseX,double mouseY,int button){
        // The sheet has no controls; Esc / outside click closes it like vanilla screens.
        return super.mouseClicked(mouseX,mouseY,button);
    }
}
