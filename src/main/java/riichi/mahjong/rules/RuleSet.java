package riichi.mahjong.rules;

public record RuleSet(int seats,int match,int reds,int minimum,int initial,int seconds) {
    public static RuleSet defaults(int seats) { return new RuleSet(seats,0,seats-1,1,seats==3?35000:25000,20); }
    public RuleSet {
        if((seats!=3&&seats!=4)||match<0||match>2||reds<0||reds>=seats||minimum<1||minimum>4||initial<1000||initial>100000||initial%100!=0||seconds<5||seconds>180) throw new IllegalArgumentException("Table rules are out of range");
    }
    public int winds() { return match==2?seats:match+1; }
    public int scheduledHands() { return winds()*seats; }
}
