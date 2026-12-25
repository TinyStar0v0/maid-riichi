package riichi.mahjong;

import com.google.gson.*;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.file.*;
import riichi.mahjong.rules.HudPlacement.Anchor;
import static riichi.mahjong.rules.HudPlacement.*;

/** One local layout per Minecraft game directory, never synchronized to the server. */
final class HudPreferences {
    record Layout(Anchor score,Anchor status,int scoreSize,int statusSize){
        Layout{
            scoreSize=sizePercent(scoreSize);
            statusSize=sizePercent(statusSize);
        }
        Layout moved(boolean scoreboard,Anchor anchor){
            return scoreboard?new Layout(anchor,status,scoreSize,statusSize):new Layout(score,anchor,scoreSize,statusSize);
        }
        Layout resized(boolean scoreboard,int percent){
            return scoreboard?new Layout(score,status,percent,statusSize):new Layout(score,status,scoreSize,percent);
        }
        int size(boolean scoreboard){return scoreboard?scoreSize:statusSize;}
    }
    static final Layout DEFAULT=new Layout(null,null,DEFAULT_SCORE_SIZE,DEFAULT_STATUS_SIZE);
    private static Layout current;
    private HudPreferences(){}

    private static Path file(){return TableAudioFiles.root().resolve("hud-layout.json");}
    static Layout get(){
        if(current!=null)return current;
        current=DEFAULT;
        Path file=file();
        if(!Files.isRegularFile(file))return current;
        try(var reader=Files.newBufferedReader(file)){
            JsonObject data=JsonParser.parseReader(reader).getAsJsonObject();
            current=new Layout(anchor(data.get("score")),anchor(data.get("status")),
                size(data.get("scoreSize"),DEFAULT_SCORE_SIZE),size(data.get("statusSize"),DEFAULT_STATUS_SIZE));
        }catch(IOException|RuntimeException e){LogUtils.getLogger().warn("Could not read local Riichi HUD layout; using defaults",e);}
        return current;
    }
    private static int size(JsonElement value,int fallback){
        if(value==null||!value.isJsonPrimitive()||!value.getAsJsonPrimitive().isNumber())return fallback;
        double percent=value.getAsDouble();
        return Double.isFinite(percent)?(int)Math.round(Math.clamp(percent,MIN_SIZE,MAX_SIZE)):fallback;
    }
    private static Anchor anchor(JsonElement value){
        if(value==null||!value.isJsonObject())return null;
        try{
            var data=value.getAsJsonObject();
            return new Anchor(data.get("x").getAsDouble(),data.get("y").getAsDouble());
        }catch(RuntimeException e){return null;}
    }
    static boolean save(Layout layout){
        if(layout.equals(get()))return true;
        Path target=file();
        try{
            Files.createDirectories(target.getParent());
            Path temporary=Files.createTempFile(target.getParent(),".hud-layout-",".tmp");
            try{
                var json=new GsonBuilder().setPrettyPrinting().serializeNulls().create();
                Files.writeString(temporary,json.toJson(layout)+"\n");
                try{Files.move(temporary,target,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}
                catch(AtomicMoveNotSupportedException e){Files.move(temporary,target,StandardCopyOption.REPLACE_EXISTING);}
            }finally{Files.deleteIfExists(temporary);}
            current=layout;return true;
        }catch(IOException|SecurityException e){
            LogUtils.getLogger().warn("Could not save local Riichi HUD layout",e);return false;
        }
    }
}
