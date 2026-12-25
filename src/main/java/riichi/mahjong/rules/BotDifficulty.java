package riichi.mahjong.rules;

public enum BotDifficulty {
    OFF(0,"off"), EASY(1,"easy"), NORMAL(2,"normal"), HARD(3,"hard"), DEBUG(4,"debug");

    public final int id;
    public final String key;
    BotDifficulty(int id,String key){this.id=id;this.key=key;}
    public boolean fillsSeats(){return this!=OFF;}
    public BotDifficulty shift(int delta){return values()[Math.floorMod(id+delta,values().length)];}
    public static BotDifficulty fromId(int id){return id>=0&&id<values().length?values()[id]:OFF;}
    public static BotDifficulty effective(boolean maidLoaded,boolean maidPractice,BotDifficulty standalone){
        return maidLoaded?(maidPractice?DEBUG:OFF):standalone;
    }
}
