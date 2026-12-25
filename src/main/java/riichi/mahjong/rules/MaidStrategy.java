package riichi.mahjong.rules;

import java.util.*;
import static riichi.mahjong.rules.Game.Move.*;
import static riichi.mahjong.rules.Tiles.*;

/** Chooses an offered action using only the seat's hand and public information. */
final class MaidStrategy {
    private static final int[] ORPHANS={0,8,9,17,18,26,27,28,29,30,31,32,33};
    private final Map<Integer,Long> shapes=new HashMap<>();
    static int distance(List<Integer> hand,int melds){return new MaidStrategy().shanten(count(hand),melds);}
    private static int[] count(List<Integer> hand){int[] a=new int[34];for(int t:hand)a[base(t)]++;return a;}

    // A suit's bit (10 * sets + 2 * partials + pair) encodes a possible decomposition.
    private long suit(int[] a,int b,int end,boolean honors){
        int key=honors?1:2,first=end;
        for(int i=b;i<end;i++){key=key*5+a[i];if(first==end&&a[i]>0)first=i;}
        if(first==end)return 1;
        Long known=shapes.get(key);if(known!=null)return known;
        int i=first;a[i]--; long bits=suit(a,b,end,honors);
        if(a[i]>0){
            a[i]--;long pair=suit(a,b,end,honors);bits|=shift(pair,0,1,0)|shift(pair,0,0,1);
            if(a[i]>0){a[i]--;bits|=shift(suit(a,b,end,honors),1,0,0);a[i]++;}a[i]++;
        }
        if(!honors){
            if(i+1<end&&a[i+1]>0){
                a[i+1]--;bits|=shift(suit(a,b,end,false),0,1,0);
                if(i+2<end&&a[i+2]>0){a[i+2]--;bits|=shift(suit(a,b,end,false),1,0,0);a[i+2]++;}a[i+1]++;
            }
            if(i+2<end&&a[i+2]>0){a[i+2]--;bits|=shift(suit(a,b,end,false),0,1,0);a[i+2]++;}
        }
        a[i]++;shapes.put(key,bits);return bits;
    }
    private static long shift(long bits,int m,int t,int p){
        long result=0;
        for(;bits!=0;bits&=bits-1){int n=Long.numberOfTrailingZeros(bits),M=n/10+m,T=n%10/2+t,P=(n&1)+p;
            if(M<=4&&T<=4&&P<=1)result|=1L<<(10*M+2*T+P);}
        return result;
    }
    private int shanten(int[] a,int melds){
        long all=1L<<(melds*10);
        for(int b=0;b<34;b+=9){long next=0,options=suit(a,b,Math.min(34,b+9),b==27);
            for(;options!=0;options&=options-1){int s=Long.numberOfTrailingZeros(options);next|=shift(all,s/10,s%10/2,s&1);}all=next;
        }
        int best=8;
        for(;all!=0;all&=all-1){int s=Long.numberOfTrailingZeros(all),m=s/10;best=Math.min(best,8-2*m-Math.min(4-m,s%10/2)-(s&1));}
        if(melds==0){
            int pairs=0,unique=0,orphans=0;boolean orphanPair=false;
            for(int c:a){if(c>0)unique++;if(c>1)pairs++;}
            for(int t:ORPHANS){if(a[t]>0)orphans++;orphanPair|=a[t]>1;}
            best=Math.min(best,Math.min(6-pairs+Math.max(0,7-unique),13-orphans-(orphanPair?1:0)));
        }
        return best;
    }
    private record Efficiency(int shanten,int copies,boolean furiten) {}
    private Efficiency efficiency(int[] a,int melds,int[] seen,int seats,List<Integer> history,int discarded){
        int s=shanten(a,melds),copies=0;boolean furiten=false;
        for(int t=0;t<34;t++)if(allowed(t,seats)&&a[t]<4){
            if(s>0&&seen[t]>=4)continue;
            a[t]++;boolean improves=shanten(a,melds)<s;a[t]--;
            if(improves){copies+=Math.max(0,4-seen[t]);if(s==0)furiten|=discarded==t||history.contains(t);}
        }
        return new Efficiency(s,copies,furiten);
    }
    private static double danger(Game g,int self,int t,int[] seen){
        double risk=0;
        for(int i=0;i<g.rules.seats();i++){
            var opp=g.seat(i);if(i==self||opp.riichi()==0||opp.history.contains(t))continue;
            if(honor(t))risk+=seen[t]>=4?.05:seen[t]>=3?.35:seen[t]==2?1:1.7;
            else{int r=t%9;double v=edge(t)?1.35:2.5;
                if((r<=2&&opp.history.contains(t+3))||(r>=6&&opp.history.contains(t-3)))v*=.48;
                risk+=seen[t]==4?v*.83:v;}
        }
        return risk;
    }
    Game.Action choose(Game g,int self,List<Game.Action> legal){return choose(g,self,legal,BotDifficulty.NORMAL);}
    Game.Action choose(Game g,int self,List<Game.Action> legal,BotDifficulty difficulty){
        if(legal.isEmpty()||difficulty==BotDifficulty.OFF||difficulty==BotDifficulty.DEBUG)return null;
        for(var x:legal)if(x.move()==TSUMO||x.move()==RON)return x;
        if(difficulty==BotDifficulty.EASY)return easy(g,self,legal);
        boolean hard=difficulty==BotDifficulty.HARD;
        var seat=g.seat(self);int melds=seat.melds.size(),seats=g.rules.seats();
        int[] a=count(seat.hand),seen=a.clone(),bonus=new int[34];
        for(int d:g.dora()){seen[base(d)]++;bonus[dora(d,seats)]++;}
        for(int i=0;i<seats;i++){
            var p=g.seat(i);for(var t:p.river)seen[base(t.tile())]++;
            for(var m:p.melds)for(int t:m.tiles())seen[base(t)]++;
            seen[30]+=p.kita();
        }
        if(g.phase()==Game.Phase.REPLY){
            var pass=legal.stream().filter(x->x.move()==PASS).findFirst().orElse(null);
            if(g.robbing()||g.rules.minimum()>1)return pass;
            int tile=base(g.offered()),prev=shanten(a,melds),wind=27+g.wind(),own=27+Math.floorMod(self-g.dealer(),seats);
            if(prev==0)return pass;
            boolean yaku=seat.melds.stream().anyMatch(m->m.kind()!=Scoring.Kind.CHI&&valued(m.start(),wind,own));
            Game.Action best=pass;double value=Double.NEGATIVE_INFINITY;
            for(var x:legal){
                if(x.move()!=CHI&&x.move()!=PON)continue;
                if(!yaku&&!(x.move()==PON&&valued(tile,wind,own)))continue;
                int[] after=a.clone();for(int t:x.tiles())after[base(t)]--;
                int swap=x.move()==CHI?Game.swapTile(tile,x.index()):-1;
                for(int t=0;t<34;t++)if(after[t]>0&&t!=tile&&t!=swap){
                    after[t]--;int s=shanten(after,melds+1);after[t]++;
                    double v=20*(prev-s)-(hard?8:4)*danger(g,self,t,seen)+x.tiles().stream().filter(q->q>=34).count();
                    if(s<prev&&v>value){value=v;best=x;}
                }
            }
            return best;
        }
        for(var x:legal)if(x.move()==KITA)return x;
        // Hard accepts legal concealed kans when nobody else has declared Riichi.
        if(hard){
            boolean threatened=false;
            for(int i=0;i<seats;i++)threatened|=i!=self&&g.seat(i).riichi()>0;
            if(!threatened)for(var x:legal)if(x.move()==CLOSED_KAN)return x;
        }
        var choices=new HashMap<Integer,Efficiency>();var riichi=new HashMap<Integer,Game.Action>();
        for(var x:legal)if(x.move()==RIICHI)riichi.put(x.index(),x);
        Game.Action best=null;double value=Double.NEGATIVE_INFINITY;Efficiency bestEff=null;double bestRisk=0;
        for(var x:legal)if(x.move()==DISCARD){
            int actual=seat.hand.get(x.index()),t=base(actual);a[t]--;
            var e=choices.computeIfAbsent(t,k->efficiency(a,melds,seen,seats,seat.history,k));a[t]++;
            double risk=danger(g,self,t,seen);
            double v=-18*e.shanten()+(hard?3.3:2.8)*Math.sqrt(e.copies())-(e.furiten()?(hard?8:4):0)
                -risk*(hard?(e.shanten()==0?3.1:e.shanten()==1?8:20):(e.shanten()==0?2.1:e.shanten()==1?5:10))
                -(hard?4.5:3.6)*(bonus[t]+(actual>=34?1:0))
                +(edge(t)?.14:0)+(x.index()==seat.draw?.08:0);
            if(v>value){best=x;value=v;bestEff=e;bestRisk=risk;}
        }
        if(best!=null&&riichi.containsKey(best.index())&&bestEff.copies()>0&&!bestEff.furiten()&&bestRisk<4.2&&g.rules.minimum()<=2)
            return riichi.get(best.index());
        return best;
    }
    /** Beginner: shape only. No ukeire or defense calculation, and no optional open calls or riichi. */
    private Game.Action easy(Game g,int self,List<Game.Action> legal){
        for(var action:legal)if(action.move()==PASS||action.move()==KITA)return action;
        var seat=g.seat(self);int[] hand=count(seat.hand);
        Game.Action best=null; double score=Double.NEGATIVE_INFINITY;
        for(var a:legal)if(a.move()==DISCARD){
            int t=base(seat.hand.get(a.index()));hand[t]--;
            int connected=hand[t]*3;
            if(!honor(t))for(int d=-2;d<=2;d++)if(d!=0&&t%9+d>=0&&t%9+d<9)connected+=hand[t+d];
            double value=-8*shanten(hand,seat.melds.size())-connected*.28+(edge(t)?.2:0)+(a.index()==seat.draw?.01:0);
            hand[t]++;
            if(value>score){score=value;best=a;}
        }
        return best;
    }
    private static boolean valued(int t,int wind,int own){return t>=31||t==wind||t==own;}
}
