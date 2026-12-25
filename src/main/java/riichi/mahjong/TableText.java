package riichi.mahjong;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** Keep the language choice on the receiving Minecraft client. */
final class TableText {
    private static final String[] WINDS={"east","south","west","north"};
    private TableText() {}
    static MutableComponent wind(int index){return tr("wind."+WINDS[index]);}
    static MutableComponent namedSeat(int wind,Component name){
        var seat=tr("format.seat",wind(wind));
        return name==null?seat:tr("format.named_seat",seat,name);
    }

    static MutableComponent tr(String key,Object... args){
        return Component.translatable(Mahjong.ID+"."+key,args);
    }
}
