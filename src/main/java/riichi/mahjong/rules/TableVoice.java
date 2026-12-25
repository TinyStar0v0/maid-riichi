package riichi.mahjong.rules;

import java.util.Locale;

/** Identifiers shared by confirmed actions, on-wire cues, and optional local clips. */
public enum TableVoice {
    RIICHI, DOUBLE_RIICHI, CHI, PON, KAN, KITA, RON, TSUMO;

    public String key(){return name().toLowerCase(Locale.ROOT);}
    public static TableVoice declaration(boolean doubleRiichi){return doubleRiichi?DOUBLE_RIICHI:RIICHI;}
    public static TableVoice action(Game.Move move){
        return switch(move){
            case CHI -> CHI;
            case PON -> PON;
            case OPEN_KAN,CLOSED_KAN,ADD_KAN -> KAN;
            case KITA -> KITA;
            case RON -> RON;
            case TSUMO -> TSUMO;
            default -> throw new IllegalArgumentException("No voice cue for "+move);
        };
    }
}
