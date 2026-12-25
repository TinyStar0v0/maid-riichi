package riichi.mahjong;

import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import static riichi.mahjong.TableText.tr;

/** Formatting shared by the in-world table, rule screen and HUD. */
final class ClientTableText {
    private static final String[] WIND={"east","south","west","north"};
    private static final String[] DIR={"south","east","north","west"};
    private ClientTableText() {}

    static String t(String key,Object... args){return tr(key,args).getString();}
    static String direction(int side){return t("wind."+DIR[side]);}
    static String wind(int n){return t("wind."+WIND[n]);}
    static String seatWind(int seat,int dealer,int seats){return wind(Math.floorMod(seat-dealer,seats));}
    static String tile(int id){return t("tile."+id);}
    static String outcome(CompoundTag state){return t("result."+state.getString("result").toLowerCase(Locale.ROOT));}
    static String action(String kind){return t("action."+kind.toLowerCase(Locale.ROOT));}
    static String name(CompoundTag seat){
        String name=seat.getString("name");
        var level=Minecraft.getInstance().level;
        if(level!=null&&seat.contains("maidName")){
            // Preserve translation keys supplied by the maid mod, and preserve literal custom names as-is.
            Component component=Component.Serializer.fromJson(seat.getString("maidName"),level.registryAccess());
            if(component!=null)name=component.getString();
            return t("lobby.maid",name);
        }
        return seat.contains("botSeat")?t(seat.getBoolean("debugBot")?"lobby.practice_bot":"lobby.bot",seat.getInt("botSeat")):name;
    }
    static String award(CompoundTag award){
        String key="yaku."+award.getString("id");
        String name=award.getInt("tile")<0?t(key):t(key,tile(award.getInt("tile")));
        return t("format.yaku",name,award.getInt("value"));
    }
    static String win(CompoundTag score){
        int yakuman=score.getInt("yakuman");
        String id=score.getString("limit");
        if(yakuman>1)return t("limit.multiple_yakuman",yakuman);
        if(yakuman==1)return t("limit.yakuman");
        return id.isEmpty()?t("format.han_fu",score.getInt("han"),score.getInt("fu")):
            t("format.han_fu_limit",score.getInt("han"),score.getInt("fu"),t("limit."+id));
    }
}
