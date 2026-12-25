package riichi.mahjong.rules;
import java.util.*;
import static riichi.mahjong.rules.Game.*;
import static riichi.mahjong.rules.Scoring.*;

public class RuleChecks {
    private static int checks;
    private static void check(boolean b,String text){checks++;if(!b)throw new AssertionError(text);}
    private static List<Integer> hand(int... t){return Arrays.stream(t).boxed().toList();}
    private static Context ctx(boolean tsumo,int riichi,List<Integer> dora,List<Integer> ura){return new Context(4,0,1,tsumo,riichi,false,false,false,false,0,0,dora,ura);}
    public static void main(String[] ignored){
        for(int n=3;n<=4;n++)for(int m=0;m<3;m++) {
            var rules=new RuleSet(n,m,n-1,1,25000,5);var wall=Tiles.wall(n,n-1);
            check(rules.scheduledHands()==n*(m==2?n:m+1),"match schedule");
            check(wall.size()==(n==3?108:136)&&wall.stream().filter(t->t>=34).count()==n-1,"wall and reds");
            if(n==3)check(wall.stream().map(Tiles::base).noneMatch(t->t>=1&&t<=7),"sanma tiles");
            var g=new Game(rules,new Random(80),101);int d=g.dealer();
            for(int s=0;s<n;s++)check(g.seat(s).hand().size()==(s==d?14:13),"deal");
            check(g.liveCount()==wall.size()-14-13*n-1&&g.dora().size()==1,"dead wall");
            Action move=g.actions(d).getFirst();int drawn=g.seat(d).hand().getLast();long rev=g.revision();
            check(!g.act((d+1)%n,move,rev,101)&&!g.act(d,move,rev-1,101),"turn and stale revision");
            g.tick(200);check(g.revision()==rev,"not timed out early");g.tick(201);
            check(g.seat(d).river().equals(List.of(drawn))&&g.latestDiscard().tsumogiri(),"timeout tsumogiri");
            for(int k=0;k<3000&&g.phase()!=Phase.FINAL;k++){
                if(n==3&&g.phase()==Phase.REPLY)for(int i=0;i<n;i++)check(g.actions(i).stream().noneMatch(a->a.move()==Move.CHI),"no chi in sanma");
                g.tick(g.deadline());
            }
            check(g.phase()==Phase.FINAL&&g.wind()==rules.winds()-1&&g.handNumber()==n,"finish final wind");
            check(java.util.stream.IntStream.range(0,n).map(i->g.seat(i).points()).sum()==rules.initial()*n,"conserve points");
        }
        try {new RuleSet(3,0,3,4,25000,20);throw new AssertionError("invalid reds accepted");}catch(IllegalArgumentException expected){checks++;}
        try {new RuleSet(4,0,3,5,25000,20);throw new AssertionError("invalid minimum accepted");}catch(IllegalArgumentException expected){checks++;}
        check(Tiles.dora(0,3)==8&&Tiles.dora(8,3)==0&&Tiles.dora(30,4)==27&&Tiles.dora(33,4)==31,"dora wrap");
        var pinfu=hand(0,1,2,9,10,11,13,14,15,19,20,21,24,24);
        var score=evaluate(pinfu,List.of(),21,ctx(false,0,List.of(23),List.of(23)),1);
        check(score!=null&&score.yakuHan()==1&&score.han()==3&&score.fu()==30&&score.ron(false)==3900,"pinfu ron and only visible dora");
        check(evaluate(pinfu,List.of(),21,ctx(false,0,List.of(23),List.of()),2)==null,"dora cannot meet minimum");
        var self=evaluate(pinfu,List.of(),21,ctx(true,1,List.of(),List.of(23)),1);
        check(self!=null&&self.han()==5&&self.fu()==20&&self.tsumo(false,true)==4000&&self.tsumo(false,false)==2000,"pinfu tsumo ura and transfers");
        var pairs=evaluate(hand(0,0,9,9,10,10,18,18,25,25,29,29,33,33),List.of(),33,ctx(false,0,List.of(),List.of()),1);
        check(pairs!=null&&pairs.han()==2&&pairs.fu()==25&&pairs.ron(false)==1600,"seven pairs");
        var aka=evaluate(hand(0,1,2,9,10,11,35,14,15,19,20,21,24,24),List.of(),21,ctx(false,0,List.of(),List.of()),1);
        check(aka!=null&&aka.han()==2&&aka.awards().contains(new Award("aka_dora",1)),"red dora");
        var kokushi=hand(0,8,9,17,18,26,27,28,29,30,31,32,33,33);
        check(evaluate(kokushi,List.of(),33,ctx(false,0,List.of(),List.of()),4).yakuman()==1,"yakuman and minimum");
        for(boolean blocked:List.of(false,true)){
            var g=new Game(RuleSet.defaults(4),new Random(1234),0);int d=g.dealer(),n=(d+1)%4;
            var hand=g.seat(n).hand;hand.clear();hand.addAll(pinfu);hand.remove(Integer.valueOf(21));
            g.seat(d).hand.set(13,21);if(blocked)g.seat(n).history.add(21);
            check(waits(hand,List.of(),4).contains(21),"two-sided wait");
            var discard=g.actions(d).stream().filter(a->a.move()==Move.DISCARD&&a.index()==13).findFirst().orElseThrow();g.act(d,discard,g.revision(),0);
            check(g.actions(n).stream().anyMatch(a->a.move()==Move.RON)!=blocked,"discard furiten");
            if(!blocked){g.tick(g.deadline());check(g.seat(n).furiten==false,"passing clears when own draw begins");}
        }
        var g=new Game(RuleSet.defaults(4),new Random(99),0);int dealer=g.dealer();var d=g.seat(dealer);d.hand.clear();d.hand.addAll(kokushi);
        var win=g.actions(dealer).stream().filter(a->a.move()==Move.TSUMO).findFirst().orElseThrow();
        check(g.act(dealer,win,g.revision(),0)&&g.result().repeat(),"dealer win repeats");
        check(g.drainTableNotices().equals(List.of(new TableNotice(Move.TSUMO,0)))&&g.drainTableNotices().isEmpty(),"tsumo gives one public notice");
        g.tick(g.deadline());check(g.handNumber()==1&&g.dealer()==dealer&&g.honba()==1,"renchan keeps round and adds honba");
        for(int n=3;n<=4;n++)for(int seed=0;seed<14;seed++){
            var rng=new Random(seed+987);var match=new Game(RuleSet.defaults(n),new Random(seed),0);
            for(int k=0;k<3500&&match.phase()!=Phase.FINAL;k++){
                int seat=-1;List<Action> play=List.of();
                if(match.phase()==Phase.TURN){seat=match.turn();play=match.actions(seat);check(play.stream().anyMatch(a->a.move()==Move.DISCARD),"legal discard during every turn");}
                else for(int i=0;i<n&&play.isEmpty();i++){play=match.actions(i);seat=i;}
                if(play.isEmpty()){match.tick(match.deadline());continue;}
                Action action=play.stream().filter(x->x.move()==Move.TSUMO||x.move()==Move.RON||x.move()==Move.KITA).findFirst().orElse(play.get(rng.nextInt(play.size())));
                check(match.act(seat,action,match.revision(),0),"offered action is executable");
                int points=0;for(int i=0;i<n;i++)points+=match.seat(i).points();
                check(points+1000*match.sticks()==n*match.rules.initial(),"points plus deposits conserved");
            }
            check(match.phase()==Phase.FINAL,"varied actions reach a final result");
        }
        tabletop(pinfu,kokushi);
        discardOriginChecks(pinfu);
        tableNoticeChecks(pinfu);
        voiceCueChecks(pinfu);
        waitAndExhaustive(pinfu);
        revisionChecks(pinfu);
        northViewChecks();
        autoRiichiChecks(pinfu);
        botDifficultyChecks(pinfu);
        uprightChecks();
        scaledTableChecks();
        readableTableChecks(pinfu);
        hudPlacementChecks();
        RecordChecks.run();
        System.out.println("Rule checks passed: "+checks);
    }
    private static void hudPlacementChecks(){
        for(int count=3;count<=4;count++)for(int dealer=0;dealer<count;dealer++)for(int seat=0;seat<count;seat++){
            int wind=Math.floorMod(seat-dealer,count);
            var names=List.of("Alice","Bob","Chen","Dai");
            check(names.get(TablePresentation.seatForWind(wind,dealer,count)).equals(names.get(seat)),
                "the scoreboard and chat map back from a rotating wind to the correct name");
        }
        var score=HudPlacement.drag(null,400,240,128,90,170,26);
        var status=HudPlacement.drag(null,400,240,260,43,22,150);
        check(HudPlacement.place(score,400,240,128,90,8,8).equals(new HudPlacement.Bounds(170,26,128,90)),
            "score anchor faithfully restores its position");
        check(HudPlacement.place(status,400,240,260,43,0,0).equals(new HudPlacement.Bounds(22,150,260,43)),
            "status anchor stores a separate position");
        var edge=HudPlacement.drag(score,400,240,128,90,1000,-12);
        var small=HudPlacement.place(edge,200,110,140,95,8,8);
        check(small.x()==60&&small.y()==0&&small.contains(199,4)&&!small.contains(200,4),
            "dragging past edges clamps the whole panel and adapts to resolution");
        check(HudPlacement.place(null,400,240,128,90,8,8).equals(new HudPlacement.Bounds(8,8,128,90)),
            "reset restores default top-left scoreboard");
        check(HudPlacement.panelScale(HudPlacement.DEFAULT_SCORE_SIZE,400,240,128,90)==.8f
            &&HudPlacement.panelScale(HudPlacement.DEFAULT_STATUS_SIZE,400,240,128,90)==1f,
            "default HUD sizes stay compatible with saved positions");
        float compact=HudPlacement.panelScale(80,400,240,128,90);
        var compactCorner=HudPlacement.place(edge,400,240,(int)Math.ceil(128*compact),(int)Math.ceil(90*compact),8,8);
        check(compactCorner.equals(new HudPlacement.Bounds(297,0,103,72))&&compactCorner.contains(399,71)&&!compactCorner.contains(296,71),
            "the saved anchor and drag hitbox use the new painted bounds");
        check(HudPlacement.panelScale(50,400,240,128,90)==.5f
            &&HudPlacement.panelScale(150,400,240,128,90)==1.5f,"either panel can shrink or grow");
        check(HudPlacement.sizePercent(-1)==50&&HudPlacement.sizePercent(151)==150,"saved sizes are bounded");
        check(Math.abs(HudPlacement.panelScale(80,100,90,160,120)-.48f)<1e-6
            &&Math.abs(HudPlacement.panelScale(150,100,90,160,120)-.6f)<1e-6,"small windows still fit both panels");
        float enlarged=HudPlacement.panelScale(150,400,240,128,90);
        var resized=HudPlacement.place(edge,400,240,(int)Math.ceil(128*enlarged),(int)Math.ceil(90*enlarged),8,8);
        check(resized.equals(new HudPlacement.Bounds(208,0,192,135))&&resized.contains(399,134),
            "the dragged edge anchor and hitbox remain aligned with an enlarged panel");
        try {new HudPlacement.Anchor(Double.NaN,0);throw new AssertionError("accepted invalid HUD position");}
        catch(IllegalArgumentException expected){checks++;}
    }

    private static void tabletop(List<Integer> pinfu,List<Integer> kokushi){
        var positions=new HashSet<Integer>();for(int z=-1;z<=1;z++)for(int x=-1;x<=1;x++){
            int part=TableFootprint.part(x,z);positions.add(part);
            check(TableFootprint.x(part)==x&&TableFootprint.z(part)==z,"nine cells forward/back to the same anchor");
        }
        check(positions.size()==9&&TableFootprint.part(0,0)==TableFootprint.CORE,"one controller cell");
        for(int side=0;side<4;side++){
            var row=BoardGeometry.hand(side,12,false,14,true,false);var draw=BoardGeometry.hand(side,13,true,14,true,false);
            var diff=draw.at().sub(row.at());check(Math.abs(Math.sqrt(diff.dot(diff))-2*BoardGeometry.STEP)<1e-9,"spaced drawn slot");
            var origin=row.at().plus(BoardGeometry.rot(new BoardGeometry.V(0,.66,.61),side));
            var direction=row.at().plus(new BoardGeometry.V(0,.05,0)).sub(origin).unit();
            check(Double.isFinite(row.hit(origin,direction))&&!Double.isFinite(draw.hit(origin,direction)),"world pick uses the same rotated cuboid as rendering");
            check(!Double.isFinite(row.hit(origin,direction.mul(-1))),"ignore slots behind the player");
        }
        for(int n=3;n<=4;n++){
            var g=new Game(RuleSet.defaults(n),new Random(72),0);
            for(int seat=0;seat<n;seat++){
                check(TablePresentation.hand(g,-1,seat,true).isEmpty(),"privacy omits spectator faces");
                check(TablePresentation.hand(g,-1,seat,false).equals(g.seat(seat).hand()),"optional spectator faces");
                for(int viewer=0;viewer<n;viewer++)check(TablePresentation.hand(g,viewer,seat,false).isEmpty()==(viewer!=seat),"seated player only gets own hand even with privacy off");
            }
            for(int used=0;used<=4;used++){
                var dora=List.of(0,2,4,6,8).subList(0,used+1);var wall=TablePresentation.wall(n,36-used,used,dora);
                check(wall.size()==50-used&&wall.stream().filter(TablePresentation.WallTile::dead).count()==14,"wall and dead-wall counts");
                check(wall.reversed().stream().filter(t->t.face()>=0).map(TablePresentation.WallTile::face).toList().equals(dora),"only legal indicators are exposed, counting away from the opening");
            }
            int i=g.dealer();var s=g.seat(i);int draw=s.hand.getLast();
            g.preferences(i,false,false,0);check(g.reorder(i,0,12)&&!g.reorder(i,13,0),"manual reorder excludes the drawn tile");
            check(s.hand.getLast()==draw,"rearranging does not alter tsumogiri");
            g.preferences(i,true,false,0);var order=s.hand.subList(0,13);check(order.equals(order.stream().sorted(Tiles.ORDER).toList())&&s.hand.getLast()==draw,"autosort restores order, preserves draw slot");
        }
        var g=new Game(RuleSet.defaults(4),new Random(1234),0);int d=g.dealer(),n=(d+1)%4;
        var target=g.seat(n).hand;target.clear();target.addAll(pinfu);target.remove(Integer.valueOf(21));
        g.seat(d).hand.set(13,21);var discard=g.actions(d).stream().filter(a->a.move()==Move.DISCARD&&a.index()==13).findFirst().orElseThrow();
        g.act(d,discard,g.revision(),0);check(g.actions(n).stream().anyMatch(a->a.move()==Move.CHI)&&g.actions(n).stream().anyMatch(a->a.move()==Move.RON),"fixture permits chi and ron");
        g.preferences(n,true,true,0);check(g.actions(n).stream().map(Action::move).toList().equals(List.of(Move.RON,Move.PASS)),"no calls keeps the ron choice");
        check(SeatLayout.seat(0,2,3)==0&&SeatLayout.seat(2,0,3)==1&&SeatLayout.seat(-2,0,3)==2&&SeatLayout.seat(0,-2,3)==-1,"sanma physical seats");
        check(SeatLayout.seat(0,-2,4)==2&&SeatLayout.nearestFree(0,-3,4,0)==2&&SeatLayout.nearestFree(0,-3,4,15)==-1,"yonma north and full board");
        check(SeatLayout.joinSlot(0,-3,3,0)==-1&&SeatLayout.joinSlot(.9,-1.2,3,0)==-1&&SeatLayout.joinSlot(1.2,-.9,3,0)==1,"sanma north rejects lobby join, east still works");
        check(SeatLayout.joinSlot(0,-3,4,0)==2&&SeatLayout.hasSide(2,4)&&!SeatLayout.hasSide(2,3),"yonma north retained and client/server share lobby side rules");
        check(SeatLayout.nearestFree(2,0,4,(1<<1)|(1<<0)|(1<<2))==3,"exclusive reserved stool slot");
        check(MaidStrategy.distance(pinfu,0)==-1&&MaidStrategy.distance(pinfu.subList(0,13),0)==0,"maid standard shanten");
        check(MaidStrategy.distance(kokushi,0)==-1&&MaidStrategy.distance(kokushi.subList(0,13),0)==0,"maid kokushi shanten");
        check(MaidStrategy.distance(hand(0,0,3,3,9,9,13,13,17,17,24,24,31),0)==0,"maid seven pairs shanten");
        check(MaidStrategy.distance(hand(0,1,2,9,10,11,13,14,15,31,31),1)==-1,"maid open shanten");
        for(int players=3;players<=4;players++){
            var sim=new Game(RuleSet.defaults(players),new Random(789),0);int actions=0;
            for(int k=0;k<190&&sim.phase()!=Phase.FINAL&&sim.phase()!=Phase.RESULT;k++){
                if(sim.maidStep(i->true,k))actions++;else sim.tick(sim.deadline());
                if(sim.result()!=null)break;
            }
            check(actions>20&&sim.result()!=null,"maid choices complete a hand: "+players);
            check(java.util.stream.IntStream.range(0,players).map(i->sim.seat(i).points()).sum()+sim.sticks()*1000==players*sim.rules.initial(),"maid settlement conserves points");
            var visible=new Game(RuleSet.defaults(players),new Random(321),0);int self=visible.turn();var options=visible.actions(self);
            var before=new MaidStrategy().choose(visible,self,options);visible.seat((self+1)%players).hand.clear();
            check(options.contains(before)&&before.equals(new MaidStrategy().choose(visible,self,options)),"maid does not read opponent hand");
        }
        var winner=new Game(RuleSet.defaults(4),new Random(19),0);winner.seat(winner.turn()).hand.clear();winner.seat(winner.turn()).hand.addAll(kokushi);
        check(winner.maidStep(i->true,12)&&winner.result()!=null&&winner.result().outcome()==Game.Outcome.TSUMO,"maid claims legal win");
        var boss=new Game(RuleSet.defaults(4),new Random(19),0);int bot=boss.dealer();var tiles=boss.seat(bot).hand;tiles.clear();tiles.addAll(kokushi);
        check(boss.actions(bot).stream().anyMatch(a->a.move()==Move.TSUMO),"bot fixture could win");
        check(boss.practiceStep(i->i==bot,12)&&boss.seat(bot).river().equals(List.of(kokushi.getLast()))&&boss.latestDiscard().tsumogiri()&&boss.result()==null,"bot declines win and discards actual draw");
        var ready=new Game(RuleSet.defaults(4),new Random(37),0);int seat=ready.dealer();var own=ready.seat(seat).hand;own.clear();own.addAll(pinfu);
        ready.preferences(seat,true,true,0);check(ready.actions(seat).stream().anyMatch(a->a.move()==Move.RIICHI),"no calls never disables riichi");
        var meld=new Meld(Kind.KAN,hand(13,35,13,13));
        var added=TablePresentation.meld(meld,new Game.Call(3,35,true),0,4);
        check(added.get(0).sideways()&&added.get(0).face()==35&&added.get(1).stacked()&&added.size()==4,"added kan keeps sideways red call and stacked tile");
    }

    private static void discardOriginChecks(List<Integer> pinfu){
        for(int count:new int[]{3,4})for(boolean drawn:List.of(false,true)){
            var g=new Game(RuleSet.defaults(count),new Random(33),0);int seat=g.turn();
            var row=g.seat(seat).hand;row.set(0,13);row.set(13,13);
            g.preferences(seat,false,false,0);
            check(g.reorder(seat,0,3),"test reorders the matching copy, not the draw");
            int index=drawn?13:3;
            var action=g.actions(seat).stream().filter(a->a.move()==Move.DISCARD&&a.index()==index).findFirst().orElseThrow();
            var expected=new Discard(seat,13,drawn);
            check(g.act(seat,action,g.revision(),1)&&expected.equals(g.latestDiscard())
                &&g.seat(seat).riverDiscards().equals(List.of(expected)),"matching faces use the slot, even after reordering");
        }
        for(boolean drawn:List.of(false,true)){
            var g=new Game(RuleSet.defaults(4),new Random(1234),0);int seat=g.turn();
            var row=g.seat(seat).hand;row.clear();row.addAll(pinfu);row.remove(Integer.valueOf(21));row.add(33);
            int index=drawn?13:0;
            Collections.swap(row,13,index);
            var action=g.actions(seat).stream().filter(a->a.move()==Move.RIICHI&&a.index()==index).findFirst().orElseThrow();
            check(g.act(seat,action,g.revision(),1)&&g.latestDiscard().equals(new Discard(seat,33,drawn)),
                "the riichi declaration tile can come from the draw or from hand");
        }
        for(Move kind:List.of(Move.CHI,Move.PON,Move.OPEN_KAN)){
            var g=new Game(RuleSet.defaults(4),new Random(121),0);int seat=g.turn(),caller=(seat+1)%4;
            g.seat(seat).hand.set(13,13);
            var row=g.seat(caller).hand;row.clear();row.addAll(hand(11,12,35,13,13,17,18,22,23,24,27,29,32));
            var older=new Discard(seat,27,false);g.seat(seat).river.add(older);
            var offered=g.actions(seat).stream().filter(a->a.move()==Move.DISCARD&&a.index()==13).findFirst().orElseThrow();
            check(g.act(seat,offered,g.revision(),1),"discard offers a call");
            check(g.drainTableNotices().isEmpty(),"offering a call is not an announcement");
            var call=g.actions(caller).stream().filter(a->a.move()==kind).findFirst().orElseThrow();
            check(g.act(caller,call,g.revision(),2),"accept the call");
            if(g.phase()==Phase.REPLY)g.tick(g.deadline());
            check(g.drainTableNotices().equals(List.of(new TableNotice(kind,1)))&&g.drainTableNotices().isEmpty(),"confirmed call publishes once with correct wind");
            check(g.turn()==caller&&g.seat(seat).riverDiscards().equals(List.of(older))
                &&g.latestDiscard().equals(new Discard(seat,13,true)),"called-away tile leaves its river slot but not the most recent discard HUD");
            boolean supplemented=kind==Move.OPEN_KAN;int drawn=g.seat(caller).drawIndex();
            check(supplemented?drawn>=0:drawn<0,"only kan grants a replacement draw");
            var discard=g.actions(caller).stream().filter(a->a.move()==Move.DISCARD&&(!supplemented||a.index()==drawn)).findFirst().orElseThrow();
            check(g.act(caller,discard,g.revision(),3)&&g.latestDiscard().tsumogiri()==supplemented,
                "discard after chi/pon is from hand; discarding the replacement after kan is tsumogiri");
        }
    }

    private static void tableNoticeChecks(List<Integer> pinfu){
        for(boolean robbed:List.of(false,true)){
            var g=new Game(RuleSet.defaults(4),new Random(133),0);int seat=g.dealer();
            var actor=g.seat(seat);
            actor.hand.subList(0,3).clear();actor.draw=10;actor.hand.set(10,21);
            actor.melds.add(new Meld(Kind.PON,hand(21,21,21)));actor.calls.add(new Game.Call((seat+3)%4,21,false));
            for(int n=1;n<=3;n++){
                var other=g.seat((seat+n)%4);other.hand.clear();
                if(robbed&&n<=2){other.hand.addAll(pinfu);other.hand.remove(Integer.valueOf(21));}
                else other.hand.addAll(hand(0,0,3,3,6,6,9,11,15,18,26,29,32));
            }
            Action kan=g.actions(seat).stream().filter(a->a.move()==Move.ADD_KAN).findFirst().orElseThrow();
            check(g.act(seat,kan,g.revision(),0),"added kan attempt accepted");
            if(robbed){
                check(g.phase()==Phase.REPLY&&g.drainTableNotices().isEmpty(),"pending kan not announced");
                for(int n=1;n<=2;n++){
                    int winner=(seat+n)%4;
                    var ron=g.actions(winner).stream().filter(a->a.move()==Move.RON).findFirst().orElseThrow();
                    check(g.act(winner,ron,g.revision(),1),"valid robbery");
                }
                check(g.rinshanUsed()==0&&g.drainTableNotices().equals(List.of(new TableNotice(Move.RON,1),new TableNotice(Move.RON,2))),
                    "robbed kan is not announced; both ron notices are retained with correct winds");
            }else{
                if(g.phase()==Phase.REPLY)g.tick(g.deadline());
                check(g.rinshanUsed()==1&&g.drainTableNotices().equals(List.of(new TableNotice(Move.ADD_KAN,0))),"resolved added kan announced");
            }
            check(g.drainTableNotices().isEmpty(),"no replay on periodic table sync");
        }
        var g=riichiFixture(hand(0,0,0,9,10,11,18,19,20,21,22,23,27,0),4);
        int seat=g.turn();var kan=g.actions(seat).stream().filter(a->a.move()==Move.CLOSED_KAN).findFirst().orElseThrow();
        check(g.act(seat,kan,g.revision(),101),"legal concealed kan");
        if(g.phase()==Phase.REPLY)g.tick(g.deadline());
        check(g.drainTableNotices().equals(List.of(new TableNotice(Move.CLOSED_KAN,0))),"confirmed concealed kan announced");
    }

    private static void voiceCueChecks(List<Integer> pinfu){
        check(Arrays.stream(TableVoice.values()).map(TableVoice::key).toList()
            .equals(List.of("riichi","double_riichi","chi","pon","kan","kita","ron","tsumo")),"all eight local clip identifiers");
        for(var move:List.of(Move.OPEN_KAN,Move.CLOSED_KAN,Move.ADD_KAN))
            check(TableVoice.action(move)==TableVoice.KAN,"all three kan types share kan.ogg");
        for(var move:List.of(Move.CHI,Move.PON,Move.KITA,Move.RON,Move.TSUMO))
            check(TableVoice.action(move).name().equals(move.name()),"each successful move has its own cue");
        for(boolean doubleRiichi:List.of(false,true)){
            var g=new Game(RuleSet.defaults(4),new Random(1234),0);int dealer=g.dealer();
            var own=g.seat(dealer);own.hand.clear();own.hand.addAll(pinfu);own.hand.remove(Integer.valueOf(21));own.hand.add(33);
            if(!doubleRiichi)own.history.add(2); // A later turn isn't eligible for a double declaration.
            var declaration=g.actions(dealer).stream().filter(a->a.move()==Move.RIICHI&&a.index()==13).findFirst().orElseThrow();
            check(g.act(dealer,declaration,g.revision(),1)&&g.riichiNotice().doubleRiichi()==doubleRiichi,
                "server distinguishes the two types of riichi");
            check(TableVoice.declaration(g.riichiNotice().doubleRiichi())==(doubleRiichi?TableVoice.DOUBLE_RIICHI:TableVoice.RIICHI),
                "exactly one matching riichi clip");
        }
        for(int seats:List.of(3,4)){
            var g=new Game(RuleSet.defaults(seats),new Random(33),0);int seat=g.dealer();
            g.seat(seat).hand.set(13,30);
            var actions=g.actions(seat);
            if(seats==4){check(actions.stream().noneMatch(a->a.move()==Move.KITA),"four-player games never offer kita");continue;}
            var kita=actions.stream().filter(a->a.move()==Move.KITA).findFirst().orElseThrow();
            check(!g.act(seat,kita,g.revision()-1,1)&&g.drainTableNotices().isEmpty(),"rejected kita has no voice cue");
            int live=g.liveCount();
            check(g.act(seat,kita,g.revision(),1)&&g.seat(seat).kita()==1&&g.liveCount()==live-1,"successful kita updates the hand and draws a replacement");
            check(g.drainTableNotices().equals(List.of(new TableNotice(Move.KITA,0)))&&g.drainTableNotices().isEmpty(),
                "kita is broadcast once, in the correct player's wind");
        }
    }

    private static void waitAndExhaustive(List<Integer> pinfu){
        var g=new Game(RuleSet.defaults(4),new Random(95),0);int dealer=g.dealer(),other=(dealer+1)%4;
        var seat=g.seat(dealer);seat.hand.clear();seat.hand.addAll(pinfu);seat.hand.remove(Integer.valueOf(21));seat.hand.add(28);
        var option=g.hints(dealer,g.actions(dealer)).discards().stream().filter(h->h.index()==13).findFirst().orElseThrow();
        check(option.riichi()&&option.waitHint().tiles().stream().anyMatch(w->w.tile()==21),"aiming at an eligible discard previews tenpai and riichi");
        g.seat(other).river.add(new Discard(other,21,false));
        var publicCount=g.hints(dealer,g.actions(dealer)).discards().stream().filter(h->h.index()==13).findFirst().orElseThrow();
        var pre=option.waitHint().tiles().stream().filter(w->w.tile()==21).findFirst().orElseThrow();
        var post=publicCount.waitHint().tiles().stream().filter(w->w.tile()==21).findFirst().orElseThrow();
        check(pre.remaining()-post.remaining()==1,"a publicly discarded wait reduces its visible upper bound");
        g.seat(other).hand.set(0,21);
        check(g.hints(dealer,g.actions(dealer)).discards().stream().filter(h->h.index()==13).findFirst().orElseThrow().equals(publicCount),"concealed opponent tile does not affect your hint");
        seat.history.add(21);check(g.hints(dealer,g.actions(dealer)).current().furiten(),"discard history marks furiten even after a river tile is called away");
        seat.history.clear();seat.furiten=true;check(g.hints(dealer,g.actions(dealer)).current().furiten(),"temporary furiten in hints");
        seat.furiten=false;seat.riichiFuriten=true;check(g.hints(dealer,g.actions(dealer)).current().furiten(),"riichi furiten in hints");
        seat.riichiFuriten=false;seat.hand.set(13,21);
        var selfFuriten=g.hints(dealer,g.actions(dealer)).discards().stream().filter(h->h.index()==13).findFirst().orElseThrow();
        check(selfFuriten.waitHint().furiten(),"a hypothetical discard can create furiten");
        seat.hand.set(13,28);
        var noten=hand(0,3,6,9,12,15,18,21,24,27,28,29,30);
        check(waits(noten,List.of(),4).isEmpty(),"exhaustion fixture not in tenpai");
        for(int k=1;k<=3;k++){var h=g.seat((dealer+k)%4).hand;h.clear();h.addAll(noten);}
        g.tick(g.deadline());check(g.latestDiscard().equals(new Game.Discard(dealer,28,true)),"last discard persists beyond the click");
        for(int k=0;k<210&&g.result()==null;k++)g.tick(g.deadline());
        check(g.result()!=null&&g.result().exhaustive(),"exhaustive result distinguished from abortive draws");
        check(g.result().reveals(dealer)&&!g.result().reveals(other),"only tenpai seat reveals");
        check(TablePresentation.laidOutHand(g,other,dealer,true).size()==13&&TablePresentation.laidOutHand(g,-1,dealer,true).size()==13,"tenpai hand becomes public at exhaustive draw");
        check(TablePresentation.laidOutHand(g,-1,other,false).isEmpty()&&TablePresentation.laidOutHand(g,other,other,false).isEmpty(),"noten is face down for all viewers in settlement");
        g.tick(g.deadline());check(g.latestDiscard()==null&&g.result()==null,"new hand clears the last discard and reveal");
        check(Tiles.base(34)==4&&Tiles.base(35)==13&&Tiles.base(36)==22,"three red fives preserve distinct tile identities");
        for(int n : List.of(1,6,13,21,29,37,53,70))for(int k=0;k<n;k++){
            var b=BoardGeometry.river(k,n,-1,n/2,0,21);
            check(b.w()>0&&b.at().z()+(b.rotation()%2==0?b.l():b.w())/2<BoardGeometry.WALL_Z-BoardGeometry.L/2,"larger public river fits before the wall");
        }
    }

    private static void northViewChecks(){
        var waiting=TableLobby.assess(3,false,2,0,2,true);
        var ready=TableLobby.assess(3,false,3,0,3,true);
        check(waiting.start(false,2)==TableLobby.Start.NONE,"north starts only when three maids are seated");
        check(ready.start(false,2)==TableLobby.Start.NORTH_VIEWER&&!ready.seatedStart(),"north operator stays outside the three seats");
        for(int side:List.of(0,1,3))check(ready.start(false,side)==TableLobby.Start.NONE,"unseated start is restricted to the north");
        check(!TableLobby.assess(3,false,3,0,3,false).maidStart(),"maid that left the stool prevents start");
        check(!TableLobby.assess(3,true,3,0,2,true).maidStart(),"practice bots do not count as seated maids");
        check(!TableLobby.assess(4,false,4,0,4,true).maidStart(),"four-maid spectator start is not enabled for yonma");
        check(TableLobby.assess(3,false,3,1,2,true).start(true,2)==TableLobby.Start.SEATED,"ordinary mixed table still starts from a seated human");
        check(TableLobby.assess(4,true,1,1,0,true).start(true,2)==TableLobby.Start.SEATED,"ordinary solo practice still works");
        check(SeatLayout.joinSlot(0,-2,3,0)==-1&&SeatLayout.seat(0,-2,3)==-1,"north remains neither a player seat nor a maid seat");
        for(int i=0;i<3;i++)check(!SeatLayout.isNorthSide(BoardGeometry.side(i,3)),"no hidden north seat in a three-maid match");
        var g=new Game(RuleSet.defaults(3),new Random(789),0);
        int hands=0,changes=0;
        for(int k=0;k<2500&&g.phase()!=Phase.FINAL;k++){
            if(g.phase()==Phase.RESULT){hands++;g.tick(g.deadline());continue;}
            int[] before={g.seat(0).points(),g.seat(1).points(),g.seat(2).points()};
            if(!g.maidStep(i->true,k))g.tick(g.deadline());
            for(int i=0;i<3;i++)if(g.seat(i).points()!=before[i])changes++;
        }
        check(g.phase()==Phase.FINAL&&hands>=2&&changes>0,"three maids advance a full match with live point updates and no human turns");
        check(g.rank().size()==3&&g.seat(0).points()+g.seat(1).points()+g.seat(2).points()==3*g.rules.initial(),"spectator is never a fourth seat or counted in settlement");
    }

    private static Game riichiFixture(List<Integer> hand,int seats){
        var game=new Game(RuleSet.defaults(seats),new Random(4711),100);
        var seat=game.seat(game.turn());seat.hand.clear();seat.hand.addAll(hand);seat.riichi=1;
        return game;
    }
    private static void autoRiichiChecks(List<Integer> pinfu){
        int advance=Game.RIICHI_AUTO_DELAY;
        var normal=riichiFixture(hand(0,0,0,9,10,11,18,19,20,21,22,23,27,28),4);
        int seat=normal.turn();long begin=normal.revision();
        check(normal.actions(seat).stream().noneMatch(a->a.move()==Move.TSUMO||a.move()==Move.CLOSED_KAN),"forced draw fixture has no special action");
        normal.tick(99+advance);check(normal.revision()==begin,"draw shown for a short delay before automatic discard");
        normal.tick(100+advance);check(normal.latestDiscard().equals(new Game.Discard(seat,28,true))&&normal.discardSequence()==1,"riichi discards actual draw exactly once without waiting for timeout");
        normal.tick(100+advance);check(normal.discardSequence()==1,"new turn not recursively auto-discarded in the same tick");
        var ankan=riichiFixture(hand(0,0,0,9,10,11,18,19,20,21,22,23,27,0),4);
        check(ankan.actions(ankan.turn()).stream().anyMatch(a->a.move()==Move.CLOSED_KAN),"ankan fixture has an allowed wait-preserving kan");
        ankan.tick(100+advance);check(ankan.discardSequence()==0&&ankan.phase()==Phase.TURN,"automatic discard leaves time to declare legal ankan");
        var win=riichiFixture(pinfu,4);
        check(win.actions(win.turn()).stream().anyMatch(a->a.move()==Move.TSUMO),"tsumo fixture can win");
        win.tick(100+advance);check(win.discardSequence()==0&&win.phase()==Phase.TURN,"automatic discard leaves time for tsumo");
        var ordinary=riichiFixture(hand(0,0,0,9,10,11,18,19,20,21,22,23,27,28),4);ordinary.seat(ordinary.turn()).riichi=0;
        ordinary.tick(100+advance);check(ordinary.discardSequence()==0,"ordinary turn still waits for input");
    }
    private static void botDifficultyChecks(List<Integer> pinfu){
        check(BotDifficulty.OFF.shift(-1)==BotDifficulty.DEBUG&&BotDifficulty.DEBUG.shift(1)==BotDifficulty.OFF,"all five difficulty choices wrap");
        check(BotDifficulty.fromId(99)==BotDifficulty.OFF,"unknown difficulty fails closed");
        for(var d:BotDifficulty.values()){
            check(BotDifficulty.fromId(d.id)==d,"stable difficulty save ID");
            check(BotDifficulty.effective(false,true,d)==d,"standalone uses its own saved setting");
            check(BotDifficulty.effective(true,false,d)==BotDifficulty.OFF&&BotDifficulty.effective(true,true,d)==BotDifficulty.DEBUG,"loaded integration only uses its legacy practice toggle");
            for(int n:new int[]{3,4}){
                check(TableLobby.assess(n,d.fillsSeats(),1,1,0,true).seatedStart()==(d!=BotDifficulty.OFF),"only enabled levels allow a human to start with empty seats");
                check(!TableLobby.assess(n,d.fillsSeats(),0,0,0,true).seatedStart(),"no empty table auto-starts");
            }
        }
        var stopped=new Game(RuleSet.defaults(4),new Random(20),0);
        check(!stopped.botStep(i->true,BotDifficulty.OFF,12)&&stopped.discardSequence()==0,"off does not run a bot");
        for(var d:List.of(BotDifficulty.EASY,BotDifficulty.NORMAL,BotDifficulty.HARD,BotDifficulty.DEBUG)){
            var game=riichiFixture(pinfu,4);int dealer=game.turn();int drawn=game.seat(dealer).hand.getLast();
            check(!game.botStep(i->i!=dealer,d,112)&&game.discardSequence()==0,"never controls the human seat");
            check(game.botStep(i->i==dealer,d,112),"enabled bot acts");
            if(d==BotDifficulty.DEBUG)check(game.result()==null&&game.seat(dealer).river().equals(List.of(drawn)),"debug skips win and discards the draw");
            else check(game.result()!=null&&game.result().outcome()==Outcome.TSUMO,"regular bots take a legal win");
        }
        var kan=hand(0,0,0,9,10,11,18,19,20,21,22,23,27,0);
        for(var d:List.of(BotDifficulty.EASY,BotDifficulty.NORMAL,BotDifficulty.HARD)){
            var game=riichiFixture(kan,4);int i=game.turn();
            check(game.botStep(j->j==i,d,112),"difficulty takes a valid action on ankan fixture");
            if(d==BotDifficulty.HARD)check(game.discardSequence()==0&&(game.rinshanUsed()==1||game.robbing()),"hard uses an available concealed kan");
            else check(game.discardSequence()==1,"easy and normal do not take the same kan");
        }
        for(var d:List.of(BotDifficulty.EASY,BotDifficulty.NORMAL,BotDifficulty.HARD)){
            var game=new Game(RuleSet.defaults(3),new Random(187),0);
            for(int k=0;k<300&&game.result()==null;k++)if(!game.botStep(i->true,d,k))game.tick(game.deadline());
            check(game.result()!=null,"all smart difficulties can advance a full hand");
        }
    }
    private static void uprightChecks(){
        check(BoardGeometry.RESULT_BOARD_Z+BoardGeometry.RESULT_BOARD_DEPTH/2<.25,"settlement board remains near table center");
        for(int side=0;side<4;side++){
            var menu=BoardGeometry.menuControl(side,1,3);
            var call=BoardGeometry.uprightControl(side,1,3,true);
            var local=BoardGeometry.rot(menu.at(),-side);
            check(local.z()-menu.l()/2>BoardGeometry.MELD_Z+BoardGeometry.L/2&&local.z()+menu.l()/2<1.5,"personal menu moves to the viewer edge clear of melds");
            check(call.h()>2*call.l()&&call.at().y()>BoardGeometry.L,"call button stands above the hand");
            var eye=BoardGeometry.rot(new BoardGeometry.V(0,.80,2.17),side);
            var front=call.at().plus(new BoardGeometry.V(0,call.h()/2,0));
            var toCall=front.sub(eye).unit();
            check(Double.isFinite(call.hit(eye,toCall))&&!Double.isFinite(menu.hit(eye,toCall)),"upright call remains clickable with personal menu open");
            var tile=BoardGeometry.hand(side,9,false,21,true,false);
            var toTile=tile.at().plus(new BoardGeometry.V(0,.06,0)).sub(eye).unit();
            check(tile.hit(eye,toTile)<call.hit(eye,toTile)&&tile.hit(eye,toTile)<menu.hit(eye,toTile),"hand keeps priority over the two rails when aimed");
            for(int i=0;i<4;i++){
                var option=BoardGeometry.menuControl(side,i,4);
                var optionLocal=BoardGeometry.rot(option.at(),-side);
                var toOption=option.at().plus(new BoardGeometry.V(0,option.h(),0)).sub(eye).unit();
                double hit=option.hit(eye,toOption);
                check(Math.abs(optionLocal.x())+option.w()/2<1.5&&Double.isFinite(hit),"each of the four M controls fits and can be aimed at");
                for(int j=0;j<4;j++)if(i!=j)check(BoardGeometry.menuControl(side,j,4).hit(eye,toOption)>hit,"four M controls have independent hitboxes");
                check(option.hit(eye,toCall)>call.hit(eye,toCall)&&option.hit(eye,toTile)>tile.hit(eye,toTile),"the four-option rail leaves hand tiles and upright calls selectable");
            }
        }
    }

    private static void scaledTableChecks(){
        check(TableFootprint.TABLE_HEIGHT==17/16.0&&TableFootprint.PLAY_HEIGHT>TableFootprint.TABLE_HEIGHT
            &&TableFootprint.LEG_TOP< TableFootprint.SKIRT_TOP&&TableFootprint.SKIRT_TOP<TableFootprint.TABLE_TOP,"raised table and play-plane share their coordinates");
        check(Math.abs(BoardGeometry.W/.091-1.11)<1e-9&&Math.abs(BoardGeometry.L/.143-1.11)<1e-9
            &&Math.abs(BoardGeometry.T/.050-1.11)<1e-9,"tile width, length and thickness are larger than the previous build");
        for(int n=3;n<=4;n++){
            int stack=n==3?18:17;
            var walls=new ArrayList<BoardGeometry.Box>();
            for(int i=0;i<stack*2*n;i++)walls.add(BoardGeometry.wall(i,n,0,0));
            for(int i=0;i<walls.size();i++)for(int j=i+1;j<walls.size();j++)
                check(!overlap(walls.get(i),walls.get(j)),"enlarged wall tiles and corner stacks do not intersect");
        }
        for(int length:new int[]{8,18,24,36,68})for(int reach=0;reach<length;reach++){
            var river=new ArrayList<BoardGeometry.Box>();
            for(int i=0;i<length;i++)river.add(BoardGeometry.river(i,length,reach,reach,0,1));
            for(int i=0;i<length;i++){
                var b=river.get(i);
                check(!overlap(b,BoardGeometry.wall(17,4,0,1)),"river fits inside tile wall");
                for(int j=i+1;j<length;j++)check(!overlap(b,river.get(j)),"river rows and sideways declaration tile stay distinct");
                for(int side:new int[]{1,3})for(int k=0;k<6;k++){
                    check(!overlap(b,BoardGeometry.river(k,18,-1,5,side,1)),"perpendicular discard rows clear the river corners");
                }
            }
        }
        for(int side=0;side<4;side++){
            var meld=BoardGeometry.meldTile(BoardGeometry.MELD_RIGHT,side,21,true,false);
            var added=BoardGeometry.meldTile(BoardGeometry.MELD_RIGHT,side,21,true,true);
            var next=BoardGeometry.meldTile(BoardGeometry.MELD_RIGHT-meld.l()-BoardGeometry.MELD_GAP,side,23,false,false);
            check(!overlap(meld,next)&&!overlap(meld,added)&&Math.abs(added.at().y()-meld.h())<1e-9,"bigger melds stay spaced and the added kan stacks flush");
            for(int i=0;i<14;i++){
                var tile=BoardGeometry.hand(side,i,i==13,21,true,false);
                var front=tile.at().plus(new BoardGeometry.V(0,.07,0));
                var eye=BoardGeometry.rot(new BoardGeometry.V(BoardGeometry.rot(tile.at(),-side).x(),.90,2.30),side);
                var dir=front.sub(eye).unit();
                double hit=tile.hit(eye,dir),surface=-(eye.y()+TableFootprint.PLAY_HEIGHT-TableFootprint.TABLE_HEIGHT)/dir.y();
                check(Double.isFinite(hit)&&hit<surface,"an enlarged hand tile is selected before the raised tabletop");
                if(i<13)check(!overlap(tile,BoardGeometry.hand(side,i+1,i+1==13,21,true,false)),"enlarged hand tiles do not overlap");
            }
        }
    }
    private static boolean overlap(BoardGeometry.Box a,BoardGeometry.Box b){
        double ax=a.rotation()%2==0?a.w():a.l(),az=a.rotation()%2==0?a.l():a.w();
        double bx=b.rotation()%2==0?b.w():b.l(),bz=b.rotation()%2==0?b.l():b.w();
        return Math.abs(a.at().x()-b.at().x())<(ax+bx)/2-1e-9&&Math.abs(a.at().z()-b.at().z())<(az+bz)/2-1e-9
            &&a.at().y()<b.at().y()+b.h()-1e-9&&b.at().y()<a.at().y()+a.h()-1e-9;
    }

    private static void readableTableChecks(List<Integer> pinfu){
        var g=new Game(RuleSet.defaults(4),new Random(1234),0);int dealer=g.dealer(),next=(dealer+1)%4;
        check(g.riichiNotice()==null,"opening a match does not create a riichi chat notice");
        var own=g.seat(dealer).hand;own.clear();own.addAll(pinfu);own.remove(Integer.valueOf(21));own.add(33);
        var declaration=g.actions(dealer).stream().filter(a->a.move()==Move.RIICHI&&a.index()==13).findFirst().orElseThrow();
        check(!g.act(next,declaration,g.revision(),1)&&g.riichiNotice()==null,"rejected riichi action cannot announce");
        check(g.act(dealer,declaration,g.revision(),1)&&g.riichiNotice().equals(new Game.RiichiNotice(1,0,true)),"accepted double riichi projects the correct wind and unique discard sequence");
        g.tick(g.deadline());check(g.riichiNotice().sequence()==1,"normal replies and later draws do not emit duplicate riichi notices");
        for(int side=0;side<4;side++){
            var first=BoardGeometry.rot(BoardGeometry.river(0,18,-1,-1,side,21).at(),-side);
            check(first.z()<.510&&BoardGeometry.rot(BoardGeometry.river(17,18,-1,-1,side,21).at(),-side).z()<.818,"entire river moves closer to the wind markers");
            for(int choices:new int[]{1,3,8,14})for(int count:new int[]{2,3,4}){
                var card=BoardGeometry.uprightControl(side,0,choices,true);
                var eye=card.at().plus(BoardGeometry.rot(new BoardGeometry.V(0,.75,.95),side));
                for(int k=0;k<count;k++){
                    var icon=BoardGeometry.callTileIcon(card,k,count,35);
                    var local=BoardGeometry.rot(icon.at().sub(card.at()),-side);
                    check(Math.abs(local.x())+icon.w()/2<card.w()/2&&local.y()+icon.h()<card.h()-.025,"actual tile model fits below the action caption");
                    check(icon.face()==35&&icon.standing()&&icon.hand()==-1,"red dora preview uses the existing 3D face, not a hand interaction");
                    var ray=icon.at().plus(new BoardGeometry.V(0,icon.h()/2,0)).sub(eye).unit();
                    check(icon.hit(eye,ray)<card.hit(eye,ray),"the icon is the first hit when aimed, so route its hit to the card");
                    if(k>0)check(!overlap(icon,BoardGeometry.callTileIcon(card,k-1,count,35)),"neighboring call icons do not overlap");
                }
            }
        }
        var sanmaScores=TablePresentation.scoreRows(2,new int[]{34100,40500,29400});
        check(sanmaScores.equals(List.of(new TablePresentation.SeatPoints(0,29400),
            new TablePresentation.SeatPoints(1,34100),new TablePresentation.SeatPoints(2,40500))),
            "the HUD orders real Sanma seats by wind and never adds a North score");
        var yonmaScores=TablePresentation.scoreRows(1,new int[]{-1000,24000,35000,41000});
        check(yonmaScores.stream().map(TablePresentation.SeatPoints::points).toList().equals(List.of(24000,35000,41000,-1000))
            &&yonmaScores.getFirst().dealer()&&yonmaScores.stream().filter(TablePresentation.SeatPoints::dealer).count()==1,
            "four-player HUD shows updated or negative points and marks exactly the current dealer");
        check(TablePresentation.scoreRows(0,new int[0]).isEmpty()&&TablePresentation.scoreRows(3,new int[3]).isEmpty(),
            "incomplete snapshots have no score HUD");
        check(TableFootprint.STOOL_HEIGHT==15/16.0,"stool is three sixteenths taller");
        var eye=new BoardGeometry.V(0,TableFootprint.STOOL_HEIGHT+1.45-TableFootprint.PLAY_HEIGHT,2);
        var ownTiles=new ArrayList<BoardGeometry.Box>();
        for(int k=0;k<14;k++)ownTiles.add(BoardGeometry.hand(0,k,k==13,1,true,false));
        for(int k=0;k<136;k++)ownTiles.add(BoardGeometry.wall(k,4,0,-1));
        for(int k=0;k<18;k++){
            var target=BoardGeometry.river(k,18,-1,-1,2,21);
            var ray=target.at().plus(new BoardGeometry.V(0,target.h(),0)).sub(eye).unit();
            double hit=target.hit(eye,ray);
            check(Double.isFinite(hit)&&ownTiles.stream().noneMatch(b->b.hit(eye,ray)<hit),"raised stool sees across its own hand and the walls to the opposite river");
        }
        var calls=new Game(RuleSet.defaults(4),new Random(121),0);int from=calls.dealer(),receiver=(from+1)%4;
        calls.seat(from).hand.set(13,13);
        var row=calls.seat(receiver).hand;row.clear();row.addAll(hand(11,12,35,13,13,17,18,22,23,24,27,29,32));
        var discard=calls.actions(from).stream().filter(a->a.move()==Move.DISCARD&&a.index()==13).findFirst().orElseThrow();
        calls.act(from,discard,calls.revision(),0);
        var options=calls.actions(receiver);
        var chi=options.stream().filter(a->a.move()==Move.CHI&&a.tiles().equals(List.of(11,12))).findFirst().orElseThrow();
        var pon=options.stream().filter(a->a.move()==Move.PON&&a.tiles().contains(35)).findFirst().orElseThrow();
        var kan=options.stream().filter(a->a.move()==Move.OPEN_KAN).findFirst().orElseThrow();
        check(calls.meldPreview(receiver,chi).equals(List.of(11,12,13)),"chi shows hand tiles plus the offered tile");
        check(calls.meldPreview(receiver,pon).equals(List.of(13,13,35)),"pon preserves the chosen red five");
        check(calls.meldPreview(receiver,kan).equals(List.of(13,13,13,35)),"open kan shows all four faces");
        var add=new Action(Move.ADD_KAN,0,List.of(35));
        calls.seat(receiver).melds.add(new Meld(Kind.PON,hand(13,13,13)));
        check(calls.meldPreview(receiver,add).equals(List.of(13,13,13,35)),"added kan projects the existing pon and the actual add tile");
        check(calls.meldPreview(receiver,new Action(Move.CLOSED_KAN,13,hand(13,13,13,35))).size()==4,"closed kan preserves its four tiles");
        check(calls.meldPreview(receiver,new Action(Move.PASS)).isEmpty(),"non-meld actions never show a tile row");
    }

    private static void revisionChecks(List<Integer> pinfu){
        var g=new Game(RuleSet.defaults(4),new Random(1234),0);int d=g.dealer(),n=(d+1)%4;
        var h=g.seat(n).hand;h.clear();h.addAll(pinfu);h.remove(Integer.valueOf(21));
        g.seat(d).hand.set(13,21);
        var discard=g.actions(d).stream().filter(a->a.move()==Move.DISCARD&&a.index()==13).findFirst().orElseThrow();
        check(!g.act(n,discard,g.revision(),0)&&g.discardSequence()==0,"invalid actions do not emit a discard event");
        check(g.act(d,discard,g.revision(),0)&&g.discardSequence()==1,"accepted discard emits one public event");
        var ron=g.actions(n).stream().filter(a->a.move()==Move.RON).findFirst().orElseThrow();
        check(g.act(n,ron,g.revision(),0),"winner may confirm ron");
        if(g.phase()==Phase.REPLY)g.tick(g.deadline());
        var headline=g.result().wins().getFirst();
        check(headline.seat()==n&&headline.score().han()>=1&&headline.score().fu()==30&&g.result().outcome()==Game.Outcome.RON,"settlement headline carries the evaluated han and fu");
        check(headline.payment().equals(Integer.toString(g.result().delta().get(n)))&&!headline.yaku().isEmpty(),"ron label uses the real winning score, separately from yaku");
        var low=new Score(4,4,30,0,List.of());
        var mangan=new Score(4,4,40,0,List.of());
        var haneman=new Score(6,6,40,0,List.of(new Award("riichi",1)));
        check(low.limit().isEmpty()&&mangan.limit().equals("mangan")&&new Score(5,5,20,0,List.of()).limit().equals("mangan"),"mangan via base point cap or han");
        check(haneman.limit().equals("haneman")&&haneman.payment(true,false).equals("3000/6000")&&haneman.payment(true,true).equals("6000ALL")&&haneman.payment(false,false).equals("12000"),"haneman uses actual tsumo and ron payment levels");
        var middle=new Score(3,3,40,0,List.of());
        check(middle.payment(true,true).equals("2600ALL")&&middle.tsumo(true,false)==2600,"dealer ALL uses ceiling to hundreds");
        check(new Score(3,3,50,0,List.of()).payment(true,true).equals("3200ALL"),"ALL notation has no opponent count multiplier");
        check(new Score(8,8,30,0,List.of()).limit().equals("baiman")&&new Score(11,11,30,0,List.of()).limit().equals("sanbaiman")&&new Score(13,13,30,0,List.of()).limit().equals("counted_yakuman"),"higher capped scores show the correct tier");
        var yakuman=new Game.WinSummary(0,new Score(0,0,0,2,List.of()),true,true);
        check(yakuman.score().limit().equals("yakuman")&&yakuman.score().yakuman()==2,"yakuman retains numeric multiplier for localization");
        check(headline.yaku().contains(new Award("pinfu",1)),"yaku IDs remain language-independent");
        var honors=hand(0,1,2,9,10,11,18,19,20,27,27,27,31,31);
        var windScore=evaluate(honors,List.of(),31,new Context(4,0,0,false,0,false,false,false,false,0,0,List.of(),List.of()),1);
        check(windScore.awards().containsAll(List.of(new Award("round_wind",1,27),new Award("seat_wind",1,27))),"yakuhai exposes tile indices instead of pretranslated names");
        check(g.discardSequence()==1,"responses and settlement make no additional discard sound");
        g.tick(g.deadline());check(g.discardSequence()==1&&g.latestDiscard()==null,"discard identity survives new hand without replaying old tile");
        g.tick(g.deadline());check(g.discardSequence()==2,"automatic discard makes exactly one new event");
        check(TablePresentation.discardCue(true,true,1,2)&&!TablePresentation.discardCue(true,false,1,2)
            &&!TablePresentation.discardCue(false,true,0,2)&&!TablePresentation.discardCue(true,true,2,2)
            &&!TablePresentation.discardCue(true,true,2,0),"sound respects preference, avoids repeats and joining in progress");
        for(int side=0;side<4;side++){
            for(int count=1;count<=14;count++)for(int i=0;i<count;i++){
                var b=BoardGeometry.actionControl(side,i,count,true);
                for(int x=0;x<=1;x++)for(int z=0;z<=1;z++){
                    var local=BoardGeometry.rot(b.vertex(x,0,z),-side);
                    check(local.z()>BoardGeometry.WALL_Z+BoardGeometry.L/2&&local.z()<BoardGeometry.MELD_Z-BoardGeometry.L/2&&Math.abs(local.x())<1.10,"buttons remain between tile rows, inside adjacent hands");
                }
            }
            for(int index : List.of(0,5,9,12,13))for(double eyeHeight: new double[]{.62,1.37}){
                var hand=BoardGeometry.hand(side,index,index==13,21,true,false);
                double localX=BoardGeometry.rot(hand.at(),-side).x();
                var eye=BoardGeometry.rot(new BoardGeometry.V(localX,eyeHeight,2.4),side);
                var handRay=hand.at().plus(new BoardGeometry.V(0,.067,0)).sub(eye).unit();
                check(Double.isFinite(hand.hit(eye,handRay)),"hand ray fixture");
                for(int j=0;j<5;j++){
                    var control=BoardGeometry.actionControl(side,j,5,true);
                    check(!Double.isFinite(control.hit(eye,handRay)),"button rail cannot intercept a near-hand pick");
                }
            }
            var first=BoardGeometry.rot(BoardGeometry.hand(side,0,false,21,true,false).at(),-side);
            var draw=BoardGeometry.rot(BoardGeometry.hand(side,13,true,21,true,false).at(),-side);
            var previous=BoardGeometry.rot(BoardGeometry.hand(side,12,false,21,true,false).at(),-side);
            check(first.x()>-1.06&&first.z()<1.243&&Math.abs(draw.x()-previous.x()-2*BoardGeometry.STEP)<1e-9,"hand shifts toward center without losing the drawn-tile gap");
            check(BoardGeometry.river(0,10,-1,-1,side,21).rotation()==side,"river orientation follows the discarding seat");
            check(BoardGeometry.river(0,10,-1,0,side,21).rotation()==side+1,"riichi discard retains the physical quarter-turn");
        }
    }

}
