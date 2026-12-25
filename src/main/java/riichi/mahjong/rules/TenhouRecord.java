package riichi.mahjong.rules;

import java.time.Instant;
import java.util.*;

/** Server-side four-player Tenhou JSON projection. Does not affect rules or RNG. */
public final class TenhouRecord {
    private static final String[] WINDS={"東","南","西","北"};
    private static final Map<String,String> YAKU=Map.ofEntries(
        Map.entry("riichi","立直"),Map.entry("double_riichi","両立直"),Map.entry("ippatsu","一発"),
        Map.entry("menzen_tsumo","門前清自摸和"),Map.entry("rinshan","嶺上開花"),Map.entry("chankan","槍槓"),
        Map.entry("haitei","海底摸月"),Map.entry("houtei","河底撈魚"),Map.entry("tanyao","断幺九"),
        Map.entry("pinfu","平和"),Map.entry("chiitoitsu","七対子"),Map.entry("iipeikou","一盃口"),
        Map.entry("ryanpeikou","二盃口"),Map.entry("sanshoku_doujun","三色同順"),Map.entry("sanshoku_doukou","三色同刻"),
        Map.entry("ittsuu","一気通貫"),Map.entry("toitoi","対々和"),Map.entry("sanankou","三暗刻"),
        Map.entry("sankantsu","三槓子"),Map.entry("shousangen","小三元"),Map.entry("chanta","混全帯幺九"),
        Map.entry("junchan","純全帯幺九"),Map.entry("honroutou","混老頭"),Map.entry("honitsu","混一色"),
        Map.entry("chinitsu","清一色"),Map.entry("dora","ドラ"),Map.entry("ura_dora","裏ドラ"),Map.entry("aka_dora","赤ドラ"),
        Map.entry("tenhou","天和"),Map.entry("chiihou","地和"),Map.entry("kokushi","国士無双"),
        Map.entry("daisangen","大三元"),Map.entry("daisuushii","大四喜"),Map.entry("shousuushii","小四喜"),
        Map.entry("suuankou","四暗刻"),Map.entry("suukantsu","四槓子"),Map.entry("tsuuiisou","字一色"),
        Map.entry("chinroutou","清老頭"),Map.entry("ryuuiisou","緑一色"),Map.entry("chuuren","九蓮宝燈"));

    private final RuleSet rules;
    private final List<String> names;
    private final List<List<Object>> log=new ArrayList<>();
    private int firstDealer=-1;
    private Hand hand;

    private static final class Hand {
        final List<Integer> round,points;
        final List<List<Integer>> deals=new ArrayList<>(4);
        final List<List<Object>> draws=List.of(new ArrayList<>(),new ArrayList<>(),new ArrayList<>(),new ArrayList<>());
        final List<List<Object>> discards=List.of(new ArrayList<>(),new ArrayList<>(),new ArrayList<>(),new ArrayList<>());
        // Each open pon's encoded called tile and direction, needed to reconstruct an added kan.
        final List<Map<Integer,String>> pons=List.of(new HashMap<>(),new HashMap<>(),new HashMap<>(),new HashMap<>());
        Hand(List<Integer> round,List<Integer> points){this.round=round;this.points=points;}
    }
    public TenhouRecord(RuleSet rules,List<String> names){
        if(rules.seats()!=4||names.size()!=4)throw new IllegalArgumentException("Four seats required");
        this.rules=rules;this.names=List.copyOf(names);
    }
    RuleSet rules(){return rules;}
    private int exportSeat(int seat){return Math.floorMod(seat-firstDealer,4);}
    private <T> List<T> ordered(java.util.function.IntFunction<T> get){
        return List.of(get.apply(firstDealer),get.apply((firstDealer+1)%4),get.apply((firstDealer+2)%4),get.apply((firstDealer+3)%4));
    }
    static int tile(int face){
        return face>=34?51+face-34:face>=27?41+face-27:11+face/9*10+face%9;
    }
    private static List<Integer> tiles(List<Integer> values){return values.stream().map(TenhouRecord::tile).toList();}
    void start(Game game,int round,int honba,int sticks){
        if(firstDealer<0)firstDealer=game.dealer();
        hand=new Hand(List.of(round,honba,sticks),ordered(i->game.seat(i).points()));
        hand.deals.addAll(ordered(i->tiles(game.seat(i).hand())));
    }
    void draw(int seat,int face){hand.draws.get(exportSeat(seat)).add(tile(face));}
    void discard(Game.Discard discard,boolean riichi){
        int code=discard.tsumogiri()?60:tile(discard.tile());
        Object value=riichi?"r"+code:Integer.valueOf(code);
        hand.discards.get(exportSeat(discard.seat())).add(value);
    }
    void call(int seat,int from,int face,Game.Action action){
        int i=exportSeat(seat),relative=Math.floorMod(seat-from-1,4);
        boolean kan=action.move()==Game.Move.OPEN_KAN;
        String value=switch(action.move()){
            case CHI -> openCall('c',0,face,action.tiles());
            case PON -> openCall('p',relative,face,action.tiles());
            case OPEN_KAN -> openCall('m',relative==2?3:relative,face,action.tiles());
            default -> throw new IllegalArgumentException("Not an open call");
        };
        hand.draws.get(i).add(value);
        if(kan)hand.discards.get(i).add(0);
        if(action.move()==Game.Move.PON)hand.pons.get(i).put(Tiles.base(face),value);
    }
    private static String openCall(char marker,int index,int offered,List<Integer> used){
        var parts=new ArrayList<>(used.stream().map(f->String.valueOf(tile(f))).toList());
        parts.add(index,""+marker+tile(offered));
        return String.join("",parts);
    }
    void kan(int seat,Game.Action action,Game.Seat player){
        int i=exportSeat(seat);String value;
        int offered=action.tiles().getFirst(); // Same tile as the rule engine offers for robbing.
        if(action.move()==Game.Move.ADD_KAN){
            int base=player.melds.get(action.index()).start();
            value=hand.pons.get(i).get(base).replace("p","k"+tile(offered));
        }else{
            var rest=new ArrayList<>(action.tiles());
            rest.removeFirst();
            value=openCall('a',3,offered,rest);
        }
        hand.discards.get(i).add(value);
    }
    void finish(Game game,int source,List<int[]> transfers){
        var result=game.result();
        List<Object> end=new ArrayList<>();
        if(!result.wins().isEmpty()){
            end.add("和了");
            for(int j=0;j<result.wins().size();j++){
                var win=result.wins().get(j);int i=exportSeat(win.seat());
                int[] delta=transfers.get(j);
                end.add(ordered(seat->delta[seat]));
                List<Object> detail=new ArrayList<>(List.of(i,win.selfDraw()?i:exportSeat(source),i,score(win)));
                for(var award:win.yaku())detail.add(yaku(award,win.score().yakuman()>0));
                end.add(detail);
            }
        }else switch(result.outcome()){
            case EXHAUSTIVE -> {end.add("流局");end.add(ordered(i->result.delta().get(i)));}
            case NINE_TERMINALS -> end.add("九種九牌");
            case FOUR_RIICHI -> end.add("四家立直");
            case FOUR_WINDS -> end.add("四風連打");
            case FOUR_KANS -> end.add("四槓散了");
            default -> throw new IllegalStateException("Unrecognized draw outcome");
        }
        List<Object> row=new ArrayList<>(17);
        row.add(hand.round);row.add(hand.points);row.add(tiles(game.dora()));row.add(tiles(result.ura()));
        for(int i=0;i<4;i++){row.add(hand.deals.get(i));row.add(hand.draws.get(i));row.add(hand.discards.get(i));}
        row.add(end);log.add(row);hand=null;
    }
    private static String score(Game.WinSummary win){
        var value=win.score();
        String type=switch(value.limit()){
            case "mangan"->"満貫";case "haneman"->"跳満";case "baiman"->"倍満";case "sanbaiman"->"三倍満";
            case "counted_yakuman"->"数え役満";case "yakuman"->"役満";
            default->value.fu()+"符"+value.han()+"飜";
        };
        String payment=win.payment().replace('/','-');
        return type+(payment.endsWith("ALL")?payment.replace("ALL","点∀"):payment+"点");
    }
    private static String yaku(Scoring.Award a,boolean yakuman){
        String name=switch(a.id()){
            case "seat_wind" -> "自風 "+WINDS[a.tile()-27];
            case "round_wind" -> "場風 "+WINDS[a.tile()-27];
            case "dragon" -> "役牌 "+List.of("白","發","中").get(a.tile()-31);
            default -> YAKU.getOrDefault(a.id(),a.id());
        };
        return name+"("+(yakuman?"役満":a.value()+"飜")+")";
    }
    /** Only a completed match is exportable; no unused wall or private network data is included. */
    public Map<String,Object> document(Game game,Instant ended){
        if(game.phase()!=Game.Phase.FINAL||hand!=null||log.isEmpty())throw new IllegalStateException("Match is not finished");
        var data=new LinkedHashMap<String,Object>();
        data.put("ver","2.3");data.put("ratingc","PF4");data.put("lobby",0);
        data.put("title",List.of("Touhou Little Maid:Riichi",ended.toString()));
        data.put("name",ordered(names::get));
        data.put("rule",Map.of("disp",List.of("東風戦","東南戦","全荘戦").get(rules.match()),
            "aka51",rules.reds()==3?1:0,"aka52",rules.reds()>=1?1:0,"aka53",rules.reds()>=2?1:0));
        data.put("dan",Collections.nCopies(4,""));data.put("rate",Collections.nCopies(4,0));data.put("sx",Collections.nCopies(4,"C"));
        // The mod does not award Tenhou rating, uma or oka. Export raw final points and neutral ranking adjustments.
        var finalScores=new ArrayList<Integer>(8);
        for(int value:ordered(i->game.seat(i).points())){finalScores.add(value);finalScores.add(0);}
        data.put("sc",finalScores);data.put("log",List.copyOf(log));
        return data;
    }
}
