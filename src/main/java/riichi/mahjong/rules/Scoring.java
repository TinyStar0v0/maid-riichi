package riichi.mahjong.rules;
import java.util.*;
import static riichi.mahjong.rules.Tiles.*;

public final class Scoring {
    private Scoring() {}
    public enum Kind { CHI, PON, KAN, CLOSED_KAN }
    public record Meld(Kind kind,List<Integer> tiles) {
        public Meld { tiles=List.copyOf(tiles); }
        public int start() { return tiles.stream().mapToInt(Tiles::base).min().orElseThrow(); }
        public boolean open() { return kind!=Kind.CLOSED_KAN; }
    }
    public record Context(int seats,int wind,int seatWind,boolean tsumo,int riichi,boolean ippatsu,boolean last,boolean rinshan,boolean chankan,int first,int kita,List<Integer> dora,List<Integer> ura) {}
    public record Award(String id,int value,int tile) {
        public Award(String id,int value){this(id,value,-1);}
    }
    public record Score(int yakuHan,int han,int fu,int yakuman,List<Award> awards) {
        public int basic() {
            if(yakuman>0) return 8000*yakuman;
            if(han>=13) return 8000;
            if(han>=11) return 6000;
            if(han>=8) return 4000;
            if(han>=6) return 3000;
            return han>=5?2000:Math.min(2000,fu<<(han+2));
        }
        public String limit(){
            if(yakuman>0)return "yakuman";
            if(han>=13)return "counted_yakuman";
            if(han>=11)return "sanbaiman";
            if(han>=8)return "baiman";
            if(han>=6)return "haneman";
            return basic()==2000?"mangan":"";
        }
        /** Conventional base payment notation; honba and deposits remain in the actual seat deltas. */
        public String payment(boolean selfDraw,boolean dealer){
            if(!selfDraw)return String.valueOf(ron(dealer));
            if(dealer)return tsumo(true,false)+"ALL";
            return tsumo(false,false)+"/"+tsumo(false,true);
        }
        public int ron(boolean dealer) {return round(basic()*(dealer?6:4));}
        public int tsumo(boolean dealer,boolean payerDealer){return round(basic()*(dealer||payerDealer?2:1));}
    }
    public static int round(int n){return ((n+99)/100)*100;}
    private static final int[] ORPHANS={0,8,9,17,18,26,27,28,29,30,31,32,33};
    private record Group(int t,boolean sequence,boolean open,boolean kan) {}
    private record Shape(int pair,List<Group> groups,int form) {}
    private static int[] counts(List<Integer> tiles){int[] n=new int[34];for(int t:tiles)n[base(t)]++;return n;}
    private static List<Shape> shapes(int[] n,int melds) {
        var out=new ArrayList<Shape>();
        if(Arrays.stream(n).sum()!=14-3*melds || Arrays.stream(n).anyMatch(x->x>4)) return out;
        if(melds==0){
            if(Arrays.stream(n).filter(x->x==2).count()==7) out.add(new Shape(-1,List.of(),1));
            if(Arrays.stream(ORPHANS).allMatch(t->n[t]>=1)&&Arrays.stream(ORPHANS).map(t->n[t]).sum()==14) out.add(new Shape(-1,List.of(),2));
        }
        for(int i=0;i<34;i++)if(n[i]>=2){n[i]-=2; split(n,4-melds,i,new ArrayList<>(),out);n[i]+=2;}
        return out;
    }
    private static void split(int[] n,int left,int pair,ArrayList<Group> gs,List<Shape> out){
        int a=0;while(a<34&&n[a]==0)a++;
        if(a==34){if(left==0)out.add(new Shape(pair,List.copyOf(gs),0));return;}
        if(left==0)return;
        if(n[a]>=3){n[a]-=3;gs.add(new Group(a,false,false,false));split(n,left-1,pair,gs,out);gs.removeLast();n[a]+=3;}
        if(a<27&&a%9<7&&n[a+1]>0&&n[a+2]>0){for(int t=a;t<a+3;t++)n[t]--;gs.add(new Group(a,true,false,false));split(n,left-1,pair,gs,out);gs.removeLast();for(int t=a;t<a+3;t++)n[t]++;}
    }
    public static Set<Integer> waits(List<Integer> hand,List<Meld> melds,int seats) {
        var result=new TreeSet<Integer>(); int[] n=counts(hand),own=n.clone();
        for(var m:melds) for(int t:m.tiles) own[base(t)]++;
        for(int i=0;i<34;i++)if(own[i]<4&&allowed(i,seats)){n[i]++;if(!shapes(n,melds.size()).isEmpty())result.add(i);n[i]--;}
        return result;
    }
    public static Score evaluate(List<Integer> hand,List<Meld> melds,int winning,Context c,int minimum) {
        var full=new ArrayList<>(hand);for(var m:melds)full.addAll(m.tiles);
        int[] all=counts(full); if(Arrays.stream(all).anyMatch(x->x>4))return null;
        int w=base(winning),bonus=0;
        for(int d:c.dora)bonus+=all[dora(d,c.seats)]+(dora(d,c.seats)==30?c.kita:0);
        int visible=bonus; if(c.riichi>0)for(int d:c.ura)bonus+=all[dora(d,c.seats)]+(dora(d,c.seats)==30?c.kita:0);
        int ura=bonus-visible,red=(int)full.stream().filter(t->t>=34).count();
        Score best=null;
        for(Shape s:shapes(counts(hand),melds.size())){
            if(s.form!=0){best=better(best,score(s,-1,all,w,melds,c,minimum,visible,ura,red));continue;}
            if(s.pair==w)best=better(best,score(s,-1,all,w,melds,c,minimum,visible,ura,red));
            for(int i=0;i<s.groups.size();i++){var g=s.groups.get(i);if(g.sequence?w>=g.t&&w<=g.t+2:w==g.t)best=better(best,score(s,i,all,w,melds,c,minimum,visible,ura,red));}
        }
        return best;
    }
    private static Score better(Score a,Score b){if(b==null)return a;if(a==null)return b;return b.basic()>a.basic()||b.basic()==a.basic()&&(b.han>a.han||b.han==a.han&&b.fu>a.fu)?b:a;}
    private static class Fan {
        int n; final List<Award> awards=new ArrayList<>();
        void add(String id,int value){n+=value;awards.add(new Award(id,value));}
        void add(String id,int value,int tile){n+=value;awards.add(new Award(id,value,tile));}
    }
    private static Score score(Shape s,int win,int[] all,int w,List<Meld> melds,Context c,int minimum,int dora,int ura,int red){
        var g=new ArrayList<>(s.groups);
        for(var m:melds)g.add(new Group(m.start(),m.kind==Kind.CHI,m.open(),m.kind==Kind.KAN||m.kind==Kind.CLOSED_KAN));
        boolean closed=melds.stream().noneMatch(Meld::open), ts=c.tsumo;
        int[] seq=new int[27],trip=new int[34];int kans=0, concealed=0;
        for(int i=0;i<g.size();i++){Group j=g.get(i);if(j.sequence)seq[j.t]++;else {trip[j.t]++;if(!j.open&&(ts||win!=i))concealed++;}if(j.kan)kans++;}
        int suits=0, honors=0, simples=0, terms=0;boolean green=true;
        for(int i=0;i<34;i++)if(all[i]>0){if(honor(i))honors+=all[i];else suits|=1<<(i/9);if(!edge(i))simples+=all[i];else if(!honor(i))terms+=all[i];if(i!=19&&i!=20&&i!=21&&i!=23&&i!=25&&i!=32)green=false;}
        Fan y=new Fan();
        if(c.first==1)y.add("tenhou",1);if(c.first==2)y.add("chiihou",1);
        if(s.form==2)y.add("kokushi",1);
        if(trip[31]+trip[32]+trip[33]==3)y.add("daisangen",1);
        int winds=trip[27]+trip[28]+trip[29]+trip[30];
        if(winds==4)y.add("daisuushii",1);else if(winds==3&&s.pair>=27&&s.pair<31)y.add("shousuushii",1);
        if(concealed==4)y.add("suuankou",1);if(kans==4)y.add("suukantsu",1);
        if(suits==0)y.add("tsuuiisou",1);if(honors==0&&simples==0)y.add("chinroutou",1);if(green)y.add("ryuuiisou",1);
        if(closed&&melds.isEmpty()&&Integer.bitCount(suits)==1&&honors==0){int b=9*Integer.numberOfTrailingZeros(suits);boolean nine=all[b]>=3&&all[b+8]>=3;for(int i=1;i<8;i++)nine&=all[b+i]>0;if(nine)y.add("chuuren",1);}
        if(y.n>0)return new Score(0,0,0,y.n,List.copyOf(y.awards));
        int pairValue=s.pair<0?0:(s.pair>=31?2:0)+(s.pair==27+c.wind?2:0)+(s.pair==27+c.seatWind?2:0);
        Group wg=win<0?null:g.get(win);
        int waitFu=win<0?2:wg.sequence&&(w==wg.t+1||wg.t%9==0&&w==wg.t+2||wg.t%9==6&&w==wg.t)?2:0;
        int sequences=Arrays.stream(seq).sum();
        boolean pinfu=s.form==0&&closed&&sequences==4&&pairValue==0&&waitFu==0;
        if(c.riichi>0)y.add(c.riichi==2?"double_riichi":"riichi",c.riichi);
        if(c.ippatsu&&c.riichi>0)y.add("ippatsu",1);
        if(ts&&closed)y.add("menzen_tsumo",1);
        if(c.rinshan)y.add("rinshan",1);if(c.chankan)y.add("chankan",1);
        if(c.last&&!c.rinshan&&!c.chankan)y.add(ts?"haitei":"houtei",1);
        if(honors==0&&terms==0)y.add("tanyao",1);
        if(pinfu)y.add("pinfu",1);
        if(s.form==1)y.add("chiitoitsu",2);
        if(s.form==0){
            for(int i=31;i<34;i++)if(trip[i]>0)y.add("dragon",1,i);
            if(trip[27+c.wind]>0)y.add("round_wind",1,27+c.wind);
            if(trip[27+c.seatWind]>0)y.add("seat_wind",1,27+c.seatWind);
            if(closed){int pairs=Arrays.stream(seq).map(v->v/2).sum();if(pairs==2)y.add("ryanpeikou",3);else if(pairs==1)y.add("iipeikou",1);}
            for(int i=0;i<7;i++)if(seq[i]*seq[9+i]*seq[18+i]>0){y.add("sanshoku_doujun",closed?2:1);break;}
            for(int i=0;i<9;i++)if(trip[i]*trip[9+i]*trip[18+i]>0){y.add("sanshoku_doukou",2);break;}
            for(int i=0;i<27;i+=9)if(seq[i]*seq[i+3]*seq[i+6]>0){y.add("ittsuu",closed?2:1);break;}
            if(sequences==0)y.add("toitoi",2);
            if(concealed==3)y.add("sanankou",2);
            if(kans==3)y.add("sankantsu",2);
            if(trip[31]+trip[32]+trip[33]==2&&s.pair>=31)y.add("shousangen",2);
            if(sequences>0&&edge(s.pair)&&g.stream().allMatch(q->q.sequence?q.t%9==0||q.t%9==6:edge(q.t)))y.add(honors==0?"junchan":"chanta",honors==0?(closed?3:2):(closed?2:1));
        }
        if(simples==0&&terms>0&&honors>0)y.add("honroutou",2);
        if(Integer.bitCount(suits)==1)y.add(honors==0?"chinitsu":"honitsu",honors==0?(closed?6:5):(closed?3:2));
        int actual=y.n;if(actual<minimum)return null;
        if(dora>0)y.add("dora",dora);if(ura>0)y.add("ura_dora",ura);if(red>0)y.add("aka_dora",red);if(c.kita>0)y.add("kita",c.kita);
        int fu=s.form==1?25:20;
        if(s.form==0){
            fu+=pairValue+waitFu+(ts?(pinfu?0:2):(closed?10:0));
            for(int i=0;i<g.size();i++){Group q=g.get(i);if(!q.sequence)fu+=(q.open||!ts&&win==i?2:4)*(edge(q.t)?2:1)*(q.kan?4:1);}
            if(fu==20&&!ts)fu=30;fu=((fu+9)/10)*10;
        }
        return new Score(actual,y.n,fu,0,List.copyOf(y.awards));
    }
}
