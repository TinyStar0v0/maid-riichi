package riichi.mahjong.rules;

import java.util.*;
import java.util.function.IntPredicate;
import static riichi.mahjong.rules.Tiles.*;
import static riichi.mahjong.rules.Scoring.*;

public final class Game {
    public enum Move { DISCARD, RIICHI, TSUMO, RON, PASS, CHI, PON, OPEN_KAN, CLOSED_KAN, ADD_KAN, KITA, ABORT, NEXT }
    public enum Phase { TURN, REPLY, RESULT, FINAL }
    public record Action(Move move,int index,List<Integer> tiles) {
        Action(Move move){this(move,-1,List.of());}
    }
    public record Call(int from,int tile,boolean added) {}
    public static final class Seat {
        final ArrayList<Integer> hand=new ArrayList<>();
        final ArrayList<Meld> melds=new ArrayList<>();
        final ArrayList<Call> calls=new ArrayList<>();
        final ArrayList<Discard> river=new ArrayList<>();
        final ArrayList<Integer> history=new ArrayList<>();
        int riichi,kita,points,draw=-1,blocked=-1,blockedOther=-1;
        int riverRiichi=-1;
        boolean ippatsu,furiten,riichiFuriten,rinshan,stick;
        boolean autoSort=true, noCalls;
        Seat(int points){this.points=points;}
        public int points(){return points;} public int kita(){return kita;} public int riichi(){return riichi;}
        public List<Integer> river(){return river.stream().map(Discard::tile).toList();}
        public List<Discard> riverDiscards(){return List.copyOf(river);}
        public List<Meld> melds(){return List.copyOf(melds);}
        public List<Integer> hand(){return List.copyOf(hand);} public int drawIndex(){return draw;}
        public List<Call> calls(){return List.copyOf(calls);}
        public int riverRiichi(){return riverRiichi;} public boolean stick(){return stick;}
        public int handSize(){return hand.size();}
        void reset(){hand.clear(); melds.clear();calls.clear();river.clear();history.clear();riichi=kita=0;draw=blocked=blockedOther=riverRiichi=-1;ippatsu=furiten=riichiFuriten=rinshan=stick=false;}
        boolean closed(){return melds.stream().noneMatch(Meld::open);}
    }
    public record WinSummary(int seat,Score score,boolean selfDraw,boolean dealer) {
        public String payment(){return score.payment(selfDraw,dealer);}
        public List<Award> yaku(){return score.awards();}
    }
    public enum Outcome { TSUMO, RON, EXHAUSTIVE, NINE_TERMINALS, FOUR_RIICHI, FOUR_WINDS, FOUR_KANS }
    public record Result(Outcome outcome,List<Integer> delta,List<Integer> ura,boolean repeat,boolean draw,int tenpaiMask,List<WinSummary> wins) {
        public boolean exhaustive(){return tenpaiMask>=0;}
        public boolean reveals(int seat){return exhaustive()&&(tenpaiMask&(1<<seat))!=0;}
    }
    public record Discard(int seat,int tile,boolean tsumogiri) {}
    public record RiichiNotice(long sequence,int wind,boolean doubleRiichi) {}
    /** Public result of an action, not an option offered to a player. */
    public record TableNotice(Move move,int wind) {}
    public record Wait(int tile,int remaining) {}
    public record WaitHint(List<Wait> tiles,boolean furiten,boolean silentRon) {}
    public record DiscardHint(int index,boolean riichi,WaitHint waitHint) {}
    public record Hints(WaitHint current,List<DiscardHint> discards) {}
    public final RuleSet rules;
    private final Random random;
    private final Seat[] seats;
    private HandWall wall;
    private final TenhouRecord record;
    private final Map<Integer,List<Action>> offers=new LinkedHashMap<>();
    private final Map<Integer,Action> replies=new HashMap<>();
    private Phase phase;
    private int dealer,round,honba,sticks,turn,source=-1,offered=-1,kans,rinshanUsed,initialDealer;
    private int riichiDeclarer=-1;
    private Action pendingKan;
    private boolean uninterrupted,lastDiscard,matchEnds;
    public static final int RIICHI_AUTO_DELAY=8;
    private long deadline,revision,drawTime;
    private Result result;
    private Discard latestDiscard;
    private long discardSequence;
    private RiichiNotice riichiNotice;
    private final ArrayList<TableNotice> notices=new ArrayList<>();

    public Game(RuleSet rules,Random random,long now){
        this(rules,random,now,null);
    }
    public Game(RuleSet rules,Random random,long now,TenhouRecord record){
        if(record!=null&&(rules.seats()!=4||!rules.equals(record.rules())))throw new IllegalArgumentException("Record rules must match the four-player game");
        this.record=record;
        this.rules=rules;this.random=random;seats=new Seat[rules.seats()]; Arrays.setAll(seats,i->new Seat(rules.initial()));
        dealer=initialDealer=random.nextInt(seats.length);newHand(now);
    }
    private void newHand(long now){
        wall=new HandWall(rules,random);
        for(Seat s:seats){s.reset();for(int j=0;j<13;j++)s.hand.add(wall.draw());s.hand.sort(ORDER);}
        kans=rinshanUsed=0;uninterrupted=true;result=null;latestDiscard=null;offered=source=riichiDeclarer=-1;pendingKan=null;offers.clear();replies.clear();
        if(record!=null)record.start(this,round,honba,sticks);
        beginDraw(dealer,false,now);
    }
    public Phase phase(){return phase;} public Seat seat(int i){return seats[i];} public int dealer(){return dealer;} public int turn(){return turn;}
    public int wind(){return round/seats.length;} public int handNumber(){return round%seats.length+1;} public int honba(){return honba;} public int sticks(){return sticks;}
    public long deadline(){return deadline;} public long revision(){return revision;} public int liveCount(){return wall.liveCount();} public Result result(){return result;}
    public int offered(){return phase==Phase.REPLY?offered:-1;} public int source(){return phase==Phase.REPLY?source:-1;}
    public boolean robbing(){return phase==Phase.REPLY&&pendingKan!=null;}
    public Discard latestDiscard(){return latestDiscard;}
    public long discardSequence(){return discardSequence;}
    public RiichiNotice riichiNotice(){return riichiNotice;}
    public List<TableNotice> drainTableNotices(){
        if(notices.isEmpty())return List.of();
        var batch=List.copyOf(notices);notices.clear();return batch;
    }
    private void announce(int seat,Move move){notices.add(new TableNotice(move,order(dealer,seat)));}
    /** Exact tiles for a legal meld choice; this projection is sent only to that action's recipient. */
    public List<Integer> meldPreview(int seat,Action action){
        var faces=new ArrayList<>(action.tiles);
        switch(action.move){
            case CHI,PON,OPEN_KAN -> faces.add(offered);
            case ADD_KAN -> faces.addAll(seats[seat].melds.get(action.index).tiles());
            case CLOSED_KAN -> {}
            default -> {return List.of();}
        }
        faces.sort(ORDER);
        return List.copyOf(faces);
    }
    public int rinshanUsed(){return rinshanUsed;}
    public List<Integer> dora(){return indicators(false);}
    private List<Integer> indicators(boolean hidden){ var a=new ArrayList<Integer>();for(int i=0;i<=rinshanUsed;i++)a.add(wall.dead(4+2*i+(hidden?1:0))); return a; }
    public List<Integer> rank(){var l=new ArrayList<Integer>();for(int i=0;i<seats.length;i++)l.add(i);l.sort(Comparator.<Integer>comparingInt(i->-seats[i].points).thenComparingInt(i->(i-initialDealer+seats.length)%seats.length));return l;}
    private int next(int seat){return (seat+1)%seats.length;} private int order(int from,int to){return (to-from+seats.length)%seats.length;}
    private void set(Phase p,long now,int seconds){phase=p;deadline=now+seconds*20L;revision++;}
    public void preferences(int i,boolean autoSort,boolean noCalls,long now){
        Seat s=seats[i];boolean changed=s.autoSort!=autoSort||s.noCalls!=noCalls;
        boolean enableSort=!s.autoSort&&autoSort;
        s.autoSort=autoSort;s.noCalls=noCalls;
        if(enableSort)sortRow(s);
        if(changed)revision++;
        if(noCalls&&phase==Phase.REPLY&&!replies.containsKey(i)&&offers.containsKey(i)
            &&offers.get(i).stream().noneMatch(a->a.move==Move.RON))respond(i,new Action(Move.PASS),now);
    }
    private static void sortRow(Seat s){s.hand.subList(0,s.draw>=0?s.draw:s.hand.size()).sort(ORDER);}
    private void beginDraw(int i,boolean rinshan,long now){
        if(liveCount()==0&&!rinshan){exhaust(now);return;}
        Seat s=seats[turn=i];s.draw=-1;if(s.autoSort)sortRow(s);
        int tile=rinshan?wall.dead(rinshanUsed++):wall.draw();
        s.hand.add(tile);if(record!=null)record.draw(i,tile);
        s.draw=s.hand.size()-1;drawTime=now;s.rinshan=rinshan;s.blocked=s.blockedOther=-1;s.furiten=false;
        set(Phase.TURN,now,rules.seconds());
    }
    private List<Integer> removed(List<Integer> hand,int index){var t=new ArrayList<>(hand);t.remove(index);return t;}
    private List<Integer> plus(List<Integer> hand,int tile){var t=new ArrayList<>(hand);t.add(tile);return t;}
    private boolean skipDiscard(Seat s,int t){return base(t)==s.blocked||base(t)==s.blockedOther;}
    private List<Integer> matching(Seat s,int value){return s.hand.stream().filter(t->base(t)==value).toList();}
    private boolean canKan(){return kans<4&&liveCount()>0;}
    private Score score(int i,boolean tsumo){
        Seat s=seats[i]; if(tsumo&&s.draw<0)return null; int tile=tsumo?s.hand.get(s.draw):offered;
        if(!tsumo&&(s.furiten||s.riichiFuriten||!Collections.disjoint(waits(s.hand,s.melds,seats.length),s.history)))return null;
        List<Integer> hand=tsumo?s.hand:plus(s.hand,tile);
        int first=tsumo&&uninterrupted&&s.history.isEmpty()?(i==dealer?1:2):0;
        Score value=evaluate(hand,s.melds,tile,new Context(seats.length,wind(),order(dealer,i),tsumo,s.riichi,s.ippatsu,tsumo?liveCount()==0:lastDiscard,tsumo&&s.rinshan,!tsumo&&pendingKan!=null,first,s.kita,dora(),s.riichi>0?indicators(true):List.of()),rules.minimum());
        if(!tsumo&&pendingKan!=null&&pendingKan.move==Move.CLOSED_KAN&&value!=null&&value.awards().stream().noneMatch(a->a.id().equals("kokushi")))return null;
        return value;
    }
    public List<Action> actions(int i){
        if(i<0||i>=seats.length)return List.of();
        if(phase==Phase.REPLY){
            if(replies.containsKey(i))return List.of();
            var a=offers.getOrDefault(i,List.of());
            return seats[i].noCalls?a.stream().filter(x->x.move==Move.RON||x.move==Move.PASS).toList():a;
        }
        if(phase==Phase.RESULT)return List.of(new Action(Move.NEXT));
        if(phase!=Phase.TURN||i!=turn)return List.of();
        var out=new ArrayList<Action>(); Seat s=seats[i];
        boolean riichi=s.riichi==0&&s.closed()&&s.points>=1000&&liveCount()>=4&&s.draw>=0;
        for(int j=0;j<s.hand.size();j++)if(!skipDiscard(s,s.hand.get(j))&&(s.riichi==0||s.draw==j)){
            out.add(new Action(Move.DISCARD,j,List.of(s.hand.get(j))));
            if(riichi&&!waits(removed(s.hand,j),s.melds,seats.length).isEmpty())out.add(new Action(Move.RIICHI,j,List.of(s.hand.get(j))));
        }
        if(score(i,true)!=null)out.add(new Action(Move.TSUMO));
        if(s.draw>=0&&uninterrupted&&s.history.isEmpty()&&s.hand.stream().map(Tiles::base).filter(Tiles::edge).distinct().count()>=9)out.add(new Action(Move.ABORT));
        if(s.draw>=0&&seats.length==3&&liveCount()>0)for(int j=0;j<s.hand.size();j++)if(s.hand.get(j)==30&&(s.riichi==0||j==s.draw)) {out.add(new Action(Move.KITA,j,List.of()));break;}
        if(s.draw>=0&&!s.noCalls&&canKan()){
            for(int t=0;t<34;t++){
                List<Integer> group=matching(s,t);if(group.size()!=4)continue;
                if(s.riichi>0){
                    if(base(s.hand.get(s.draw))!=t)continue;
                    var after=new ArrayList<>(s.hand);after.removeAll(group);var meld=new ArrayList<>(s.melds);meld.add(new Meld(Kind.CLOSED_KAN,group));
                    if(!waits(removed(s.hand,s.draw),s.melds,seats.length).equals(waits(after,meld,seats.length)))continue;
                }
                out.add(new Action(Move.CLOSED_KAN,t,group));
            }
            if(s.riichi==0)for(int m=0;m<s.melds.size();m++)if(s.melds.get(m).kind()==Kind.PON){var group=matching(s,s.melds.get(m).start());if(!group.isEmpty())out.add(new Action(Move.ADD_KAN,m,group));}
        }
        return out;
    }
    public boolean act(int seat,Action a,long expected,long now){
        if(revision!=expected||!actions(seat).contains(a))return false;
        if(phase==Phase.REPLY){respond(seat,a,now);return true;}
        Seat s=seats[seat];
        switch(a.move){
            case DISCARD,RIICHI -> discard(seat,a.index,a.move==Move.RIICHI,now);
            case TSUMO -> win(List.of(seat),true,now);
            case KITA -> {
                s.hand.remove(a.index);s.kita++;announce(seat,Move.KITA);
                interrupt();beginDraw(seat,false,now);
            }
            case CLOSED_KAN,ADD_KAN -> {
                source=seat;pendingKan=a;offered=a.tiles.getFirst();lastDiscard=false;
                if(record!=null)record.kan(seat,a,s);
                startReply(now);
            }
            case ABORT -> abort(Outcome.NINE_TERMINALS,now);
            case NEXT -> nextHand(now);
            default -> {return false;}
        }return true;
    }
    private void discard(int i,int index,boolean declaring,long now){
        Seat s=seats[i]; boolean first=s.history.isEmpty();lastDiscard=liveCount()==0&&!s.rinshan;
        // Identical tiles can be in the standing row and the draw slot; only the index identifies the draw.
        boolean tsumogiri=index==s.draw;
        int tile=s.hand.remove(index);latestDiscard=new Discard(i,tile,tsumogiri);discardSequence++;s.draw=-1;s.blocked=s.blockedOther=-1;s.rinshan=false;
        if(record!=null)record.discard(latestDiscard,declaring);
        if(declaring||s.riichi>0&&s.riverRiichi<0)s.riverRiichi=s.river.size();
        s.river.add(latestDiscard);s.history.add(base(tile));s.ippatsu=false;if(s.autoSort)sortRow(s);
        riichiDeclarer=declaring?i:-1;
        if(declaring){
            s.riichi=first&&uninterrupted?2:1;
            riichiNotice=new RiichiNotice(discardSequence,order(dealer,i),s.riichi==2);
        }
        pendingKan=null;source=i;offered=tile;startReply(now);
    }
    private void startReply(long now){
        offers.clear();replies.clear();int t=base(offered);
        for(int n=1;n<seats.length;n++){
            int i=(source+n)%seats.length;Seat s=seats[i];var a=new ArrayList<Action>();
            if(score(i,false)!=null)a.add(new Action(Move.RON));
            if(pendingKan==null&&liveCount()>0&&s.riichi==0&&!s.noCalls){
                List<Integer> same=matching(s,t);
                if(same.size()>=2)for(List<Integer> used:choose(same,2))if(s.hand.stream().anyMatch(x->base(x)!=t))a.add(new Action(Move.PON,-1,used));
                if(same.size()>=3&&canKan())a.add(new Action(Move.OPEN_KAN,-1,same));
                if(seats.length==4&&i==next(source)&&t<27)for(int d=0;d<=2;d++){
                    int low=t-d;if(low<0||low/9!=t/9||low%9>6)continue;
                    int alternate=swapTile(t,low); int[] two=new int[2];int k=0;for(int u=low;u<=low+2;u++)if(u!=t)two[k++]=u;
                    for(int x:new LinkedHashSet<>(matching(s,two[0])))for(int y:new LinkedHashSet<>(matching(s,two[1])))if(hasDiscardAfter(s,List.of(x,y),t,alternate))a.add(new Action(Move.CHI,low,List.of(x,y)));
                }
            }
            if(!a.isEmpty()){a.add(new Action(Move.PASS));offers.put(i,List.copyOf(a));}
        }
        if(offers.isEmpty())resolve(now);else set(Phase.REPLY,now,rules.seconds());
    }
    static int swapTile(int t,int low){
        if(t==low&&t%9<6)return t+3;
        if(t==low+2&&t%9>=3)return t-3;
        return -1;
    }
    private static boolean hasDiscardAfter(Seat s,List<Integer> used,int blocked,int other){var a=new ArrayList<>(s.hand);for(int t:used)a.remove(Integer.valueOf(t));return a.stream().anyMatch(t->base(t)!=blocked&&base(t)!=other);}
    private static List<List<Integer>> choose(List<Integer> a,int num){
        var out=new LinkedHashSet<List<Integer>>();if(num==2)for(int i=0;i<a.size();i++)for(int j=i+1;j<a.size();j++)out.add(List.of(a.get(i),a.get(j)));return List.copyOf(out);
    }
    private void respond(int i,Action a,long now){
        if(a.move!=Move.RON&&offers.get(i).stream().anyMatch(x->x.move==Move.RON)){Seat s=seats[i];if(s.riichi>0)s.riichiFuriten=true;else s.furiten=true;}
        replies.put(i,a);revision++;if(replies.size()==offers.size())resolve(now);
    }
    private void resolve(long now){
        var winners=replies.entrySet().stream().filter(e->e.getValue().move==Move.RON).map(Map.Entry::getKey).sorted(Comparator.comparingInt(i->order(source,i))).toList();
        if(!winners.isEmpty()){win(winners,false,now);return;}
        if(pendingKan!=null){finishKan(now);return;}
        if(riichiDeclarer>=0){Seat s=seats[riichiDeclarer];s.points-=1000;sticks++;s.ippatsu=true;s.stick=true;riichiDeclarer=-1;}
        if(seats.length==4&&Arrays.stream(seats).allMatch(s->s.riichi>0)){abort(Outcome.FOUR_RIICHI,now);return;}
        if(seats.length==4&&uninterrupted&&Arrays.stream(seats).allMatch(s->s.history.size()==1&&s.history.getFirst()>=27&&s.history.getFirst()<=30&&s.history.getFirst().equals(seats[0].history.getFirst()))){abort(Outcome.FOUR_WINDS,now);return;}
        var call=replies.entrySet().stream().filter(e->e.getValue().move!=Move.PASS).min(Comparator.<Map.Entry<Integer,Action>>comparingInt(e->e.getValue().move==Move.CHI?1:0).thenComparingInt(e->order(source,e.getKey()))).orElse(null);
        if(call==null){beginDraw(next(source),false,now);return;}
        int i=call.getKey(),t=base(offered);Action a=call.getValue();Seat s=seats[i];
        if(record!=null)record.call(i,source,offered,a);
        for(int x:a.tiles)s.hand.remove(Integer.valueOf(x));var group=plus(a.tiles,offered);group.sort(ORDER);
        s.melds.add(new Meld(a.move==Move.CHI?Kind.CHI:a.move==Move.PON?Kind.PON:Kind.KAN,group));
        s.calls.add(new Call(source,offered,false));
        var discarder=seats[source];
        if(discarder.riverRiichi==discarder.river.size()-1)discarder.riverRiichi=-1;
        discarder.river.removeLast();interrupt();
        if(a.move==Move.OPEN_KAN){afterKan(i,now,a.move);return;}
        announce(i,a.move);
        s.draw=-1;if(s.autoSort)sortRow(s);s.rinshan=false;s.blocked=t;s.blockedOther=a.move==Move.CHI?swapTile(t,a.index):-1;turn=i;set(Phase.TURN,now,rules.seconds());
    }
    private void finishKan(long now){
        Seat s=seats[source];Action a=pendingKan;pendingKan=null;for(int x:a.tiles)s.hand.remove(Integer.valueOf(x));
        if(a.move==Move.CLOSED_KAN){s.melds.add(new Meld(Kind.CLOSED_KAN,a.tiles));s.calls.add(new Call(-1,-1,false));}
        else {
            s.melds.set(a.index,new Meld(Kind.KAN,plus(s.melds.get(a.index).tiles(),a.tiles.getFirst())));
            var call=s.calls.get(a.index);s.calls.set(a.index,new Call(call.from,call.tile,true));
        }
        interrupt();afterKan(source,now,a.move);
    }
    private void afterKan(int seat,long now,Move move){
        announce(seat,move);kans++;
        if(kans==4&&Arrays.stream(seats).filter(s->s.melds.stream().anyMatch(m->m.kind()==Kind.KAN||m.kind()==Kind.CLOSED_KAN)).count()>1){
            abort(Outcome.FOUR_KANS,now);return;
        }
        wall.replenish();beginDraw(seat,true,now);
    }
    private void interrupt(){uninterrupted=false;for(Seat s:seats)s.ippatsu=false;}
    private void win(List<Integer> winners,boolean tsumo,long now){
        int[] delta=new int[seats.length];var ura=new ArrayList<Integer>();var scores=new ArrayList<WinSummary>();
        var transfers=new ArrayList<int[]>(winners.size());
        for(int i:winners){Score s=score(i,tsumo);if(s==null)throw new IllegalStateException("missing winning score");
            scores.add(new WinSummary(i,s,tsumo,i==dealer));
            if(seats[i].riichi>0&&ura.isEmpty())ura.addAll(indicators(true));
            int[] paid=new int[seats.length];
            if(tsumo)for(int j=0;j<seats.length;j++){if(i==j)continue;int payment=s.tsumo(i==dealer,j==dealer)+100*honba;paid[j]-=payment;paid[i]+=payment;}
            else{int payment=s.ron(i==dealer)+300*honba;paid[source]-=payment;paid[i]+=payment;}
            if(i==winners.getFirst())paid[i]+=sticks*1000;
            for(int j=0;j<delta.length;j++)delta[j]+=paid[j];
            if(record!=null)transfers.add(paid);
        }
        sticks=0;
        finish(tsumo?Outcome.TSUMO:Outcome.RON,delta,ura,winners.contains(dealer),false,-1,scores,transfers,now);
        for(int i:winners)announce(i,tsumo?Move.TSUMO:Move.RON);
    }
    private void exhaust(long now){
        boolean[] ready=new boolean[seats.length];int count=0,mask=0;int[] delta=new int[seats.length];
        for(int i=0;i<seats.length;i++){ready[i]=!waits(seats[i].hand,seats[i].melds,seats.length).isEmpty();if(ready[i]){count++;mask|=1<<i;}}
        int pool=seats.length==3?2000:3000;
        if(count>0&&count<seats.length)for(int i=0;i<seats.length;i++)delta[i]=ready[i]?pool/count:-pool/(seats.length-count);
        finish(Outcome.EXHAUSTIVE,delta,List.of(),ready[dealer],true,mask,List.of(),List.of(),now);
    }
    private void abort(Outcome reason,long now){finish(reason,new int[seats.length],List.of(),true,true,-1,List.of(),List.of(),now);}
    private void finish(Outcome outcome,int[] delta,List<Integer> ura,boolean repeat,boolean draw,int tenpaiMask,List<WinSummary> scores,List<int[]> transfers,long now){
        for(int i=0;i<seats.length;i++)seats[i].points+=delta[i];
        matchEnds=!repeat&&round+1>=rules.scheduledHands();
        if(matchEnds&&sticks>0){int i=rank().getFirst();seats[i].points+=sticks*1000;delta[i]+=sticks*1000;sticks=0;}
        result=new Result(outcome,Arrays.stream(delta).boxed().toList(),List.copyOf(ura),repeat,draw,tenpaiMask,List.copyOf(scores));
        set(matchEnds?Phase.FINAL:Phase.RESULT,now,25);
        if(record!=null)record.finish(this,source,transfers);
    }
    /** Availability is an upper bound from the recipient's own hand and public tiles, never wall contents. */
    public Hints hints(int viewer,List<Action> legal){
        var empty=new WaitHint(List.of(),false,false);
        if(viewer<0||viewer>=seats.length||(phase!=Phase.TURN&&phase!=Phase.REPLY))return new Hints(empty,List.of());
        Seat self=seats[viewer];int[] seen=new int[34];
        for(int t:self.hand)seen[base(t)]++;
        for(int t:dora())seen[base(t)]++;
        for(Seat seat:seats){
            for(Discard t:seat.river)seen[base(t.tile())]++;
            for(Meld meld:seat.melds)for(int t:meld.tiles())seen[base(t)]++;
            seen[30]+=seat.kita;
        }
        if(robbing()&&source!=viewer){
            if(pendingKan.move==Move.CLOSED_KAN)seen[base(offered)]+=4;
            else seen[base(offered)]++;
        }
        var current= self.hand.size()+(self.melds.size()*3)==13? describeWait(viewer,self,self.hand,-1,seen):
            self.draw>=0?describeWait(viewer,self,removed(self.hand,self.draw),-1,seen):empty;
        var enablesRiichi=new BitSet();for(Action a:legal)if(a.move==Move.RIICHI)enablesRiichi.set(a.index);
        var out=new ArrayList<DiscardHint>();var byTile=new HashMap<Integer,WaitHint>();
        for(Action a:legal)if(a.move==Move.DISCARD){
            int t=base(self.hand.get(a.index));
            var hint=byTile.computeIfAbsent(t,k->describeWait(viewer,self,removed(self.hand,a.index),t,seen));
            out.add(new DiscardHint(a.index,enablesRiichi.get(a.index),hint));
        }
        return new Hints(current,List.copyOf(out));
    }
    private WaitHint describeWait(int viewer,Seat seat,List<Integer> hand,int discarded,int[] seen){
        Set<Integer> waits=waits(hand,seat.melds,seats.length);
        boolean furiten=!waits.isEmpty()&&(seat.furiten||seat.riichiFuriten||discarded>=0&&waits.contains(discarded)||!Collections.disjoint(waits,seat.history));
        var c=new Context(seats.length,wind(),order(dealer,viewer),false,0,false,false,false,false,0,0,List.of(),List.of());
        boolean silentRon=seat.riichi==0&&seat.closed()&&!furiten&&waits.stream().anyMatch(t->seen[t]<4&&evaluate(plus(hand,t),seat.melds,t,c,rules.minimum())!=null);
        return new WaitHint(waits.stream().map(t->new Wait(t,Math.max(0,4-seen[t]))).toList(),furiten,silentRon);
    }
    private void nextHand(long now){if(result.repeat){honba++;}else{if(result.draw)honba++;else honba=0;round++;dealer=next(dealer);}newHand(now);}
    /** Only rearranges the standing row; the drawn tile remains in its separate slot. */
    public boolean reorder(int seat,int from,int to){
        if(seat<0||seat>=seats.length||(phase!=Phase.TURN&&phase!=Phase.REPLY))return false;
        Seat s=seats[seat];int count=s.draw>=0?s.draw:s.hand.size();
        if(from<0||to<0||from>=count||to>=count||from==to)return false;
        s.hand.add(to,s.hand.remove(from));revision++;return true;
    }
    /** Practice bots never call, declare, or win. Only discard the actual draw or pass. */
    public boolean practiceStep(IntPredicate bot,long now){
        if(phase==Phase.TURN&&bot.test(turn)){
            Seat s=seats[turn];if(s.draw<0)return false;
            discard(turn,s.draw,false,now);return true;
        }
        if(phase==Phase.REPLY){
            boolean changed=false;
            for(int i:List.copyOf(offers.keySet())){
                if(phase!=Phase.REPLY)break;
                if(bot.test(i)&&!replies.containsKey(i)){respond(i,new Action(Move.PASS),now);changed=true;}
            }
            return changed;
        }
        return false;
    }
    /** Process visible legal options for seated maids using the same validator as human players. */
    public boolean maidStep(IntPredicate maid,long now){return botStep(maid,BotDifficulty.NORMAL,now);}
    public boolean botStep(IntPredicate bot,BotDifficulty difficulty,long now){
        if(difficulty==BotDifficulty.OFF)return false;
        if(difficulty==BotDifficulty.DEBUG)return practiceStep(bot,now);
        if(phase==Phase.TURN&&bot.test(turn)){
            Action choice=new MaidStrategy().choose(this,turn,actions(turn),difficulty);
            return choice!=null&&act(turn,choice,revision,now);
        }
        boolean changed=false;
        if(phase==Phase.REPLY)for(int i:List.copyOf(offers.keySet())){
            if(phase!=Phase.REPLY)break;
            if(bot.test(i)&&!replies.containsKey(i)){
                Action choice=new MaidStrategy().choose(this,i,actions(i),difficulty);
                if(choice!=null)changed|=act(i,choice,revision,now);
            }
        }
        return changed;
    }
    private boolean autoRiichiDiscard(long now){
        if(phase!=Phase.TURN||seats[turn].riichi==0||seats[turn].draw<0||now-drawTime<RIICHI_AUTO_DELAY)return false;
        var legal=actions(turn);
        if(legal.stream().anyMatch(a->a.move==Move.TSUMO||a.move==Move.CLOSED_KAN))return false;
        for(Action action:legal)if(action.move==Move.DISCARD&&action.index==seats[turn].draw){
            discard(turn,action.index,false,now);return true;
        }
        return false;
    }
    public void tick(long now){
        if(autoRiichiDiscard(now)||now<deadline)return;
        if(phase==Phase.TURN){var a=actions(turn).stream().filter(x->x.move==Move.DISCARD).toList();int drawn=seats[turn].draw;var choice=a.stream().filter(x->x.index==drawn).findFirst().orElse(a.getFirst());act(turn,choice,revision,now);}
        else if(phase==Phase.REPLY){for(int i:List.copyOf(offers.keySet()))if(!replies.containsKey(i))respond(i,new Action(Move.PASS),now);}
        else if(phase==Phase.RESULT)nextHand(now);
    }
}
