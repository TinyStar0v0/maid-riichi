package riichi.mahjong.rules;

import java.io.IOException;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;

/** Deterministic wall, recording, and filesystem checks: no Minecraft runtime. */
final class RecordChecks {
    private RecordChecks(){}
    private static void check(boolean condition,String reason){if(!condition)throw new AssertionError(reason);}
    static void run(){
        fixedWall();
        kanRecord();
        completeMatches();
        archive();
    }

    private static void fixedWall(){
        for(int seats:List.of(3,4)){
            var rules=RuleSet.defaults(seats);
            var cards=Tiles.wall(seats,rules.reds());
            Collections.shuffle(cards,new Random(9003));
            int total=cards.size(),end=total-14;
            var wall=new HandWall(rules,new Random(9003));
            for(int i=0;i<seats*13+1;i++)check(wall.draw()==cards.get(--end),"each tile dealt from the fixed wall in order");
            for(int used=0;used<=4;used++){
                var dora=new ArrayList<Integer>();
                for(int i=0;i<=used;i++)dora.add(wall.dead(4+2*i));
                var layout=TablePresentation.wall(seats,wall.liveCount(),used,dora);
                var bySlot=new HashMap<Integer,TablePresentation.WallTile>();
                for(var tile:layout)check(bySlot.put(tile.slot(),tile)==null,"each slot is used at most once");
                check(layout.stream().filter(TablePresentation.WallTile::dead).count()==14,"dead wall keeps exactly fourteen tiles");
                for(int i=0;i<4;i++){
                    int slot=total-2-2*(i/2)+(i%2);
                    var box=BoardGeometry.wall(slot,seats,0,TablePresentation.BACK);
                    check(box.at().y()==(i%2==0?BoardGeometry.T:0),"rinshan removes top then bottom");
                    check(bySlot.containsKey(slot)==(i>=used),"rinshan disappears from the opening end, in order");
                    check(wall.dead(i)==cards.get(total-1-i),"all four replacements preselected at deal");
                }
                for(int i=0;i<=4;i++){
                    int position=total-6-2*i;
                    check(bySlot.get(position).face()==(i<=used?dora.get(i):TablePresentation.BACK),"only the correct top-level indicators show");
                    check(bySlot.get(position+1).face()==TablePresentation.BACK,"ura dora stays hidden");
                }
                int boundary=total-14;
                for(int i=1;i<=used;i++)check(bySlot.get(boundary-i).dead()&&bySlot.get(boundary-i).face()==TablePresentation.BACK,
                    "replacement for dead-wall count comes from the live-wall tail and stays hidden");
                if(used<4){
                    wall.replenish();
                    check(wall.draw()==cards.get(--end),"kan does not change the next normal draw");
                }
            }
        }
    }

    private static void kanRecord(){
        var rules=RuleSet.defaults(4);var players=List.of("A","B","C","D");
        long seed=0;Game probe;
        // Find a real opening hand with a concealed kan, without injecting any tiles.
        while(true){
            probe=new Game(rules,new Random(seed),0);
            if(probe.actions(probe.dealer()).stream().anyMatch(a->a.move()==Game.Move.CLOSED_KAN))break;
            check(++seed<1000,"could not find a naturally dealt closed kan");
        }
        var record=new TenhouRecord(rules,players);var game=new Game(rules,new Random(seed),0,record);int seat=game.dealer();
        var action=game.actions(seat).stream().filter(a->a.move()==Game.Move.CLOSED_KAN).findFirst().orElseThrow();
        int normalDraw=game.seat(seat).hand().getLast(),before=game.liveCount();
        check(game.act(seat,action,game.revision(),0),"opening kan accepted");
        if(game.phase()==Game.Phase.REPLY)game.tick(game.deadline());
        check(game.rinshanUsed()==1&&game.liveCount()==before-1,"kan consumes one replacement and moves the live tail");
        var rng=new Random(seed);rng.nextInt(4);
        var original=new HandWall(rules,rng);
        int replacement=game.seat(seat).hand().getLast();
        check(replacement==original.dead(0),"engine drew the original first rinshan, not a live-wall tile");
        check(game.dora().equals(List.of(original.dead(4),original.dead(6))),"kan exposes the second correct indicator");
        var discard=game.actions(seat).stream().filter(a->a.move()==Game.Move.DISCARD&&a.index()==game.seat(seat).drawIndex()).findFirst().orElseThrow();
        check(game.act(seat,discard,game.revision(),1),"discarding the replacement is legal");
        for(int k=0;k<1800&&game.phase()!=Game.Phase.FINAL;k++)game.tick(game.deadline());
        var log=(List<?>)record.document(game,Instant.EPOCH).get("log");
        var first=(List<?>)log.getFirst();
        var draws=(List<?>)first.get(5);var discards=(List<?>)first.get(6);
        check(draws.subList(0,2).equals(List.of(TenhouRecord.tile(normalDraw),TenhouRecord.tile(replacement))),
            "JSON records the identical replacement tile immediately after the first draw");
        check(discards.getFirst() instanceof String s&&s.matches("[0-9]{6}a[0-9]{2}")&&discards.get(1).equals(60),
            "closed kan marker and replacement tsumogiri are distinct");
        check(first.get(2).equals(List.of(TenhouRecord.tile(original.dead(4)),TenhouRecord.tile(original.dead(6)))),
            "recorded indicators match the same dead wall");
    }

    private static void completeMatches(){
        var rules=RuleSet.defaults(4);var players=List.of("East \"quote\"","南","West","北");
        var coverage=new HashSet<String>();
        for(int seed=0;seed<12;seed++){
            var record=new TenhouRecord(rules,players);
            var game=new Game(rules,new Random(seed),0,record);
            var control=new Game(rules,new Random(seed),0);
            int east=game.dealer(),finished=0;
            try{record.document(game,Instant.EPOCH);throw new AssertionError("unfinished export");}catch(IllegalStateException expected){}
            for(int k=0;k<2500&&game.phase()!=Game.Phase.FINAL;k++){
                check(game.turn()==control.turn()&&game.phase()==control.phase()&&game.revision()==control.revision(),"recording does not mutate turn or revision");
                for(int s=0;s<4;s++)check(game.seat(s).hand().equals(control.seat(s).hand())&&game.seat(s).points()==control.seat(s).points(),
                    "recording uses no randomness and does not change hands or points");
                var before=game.result();
                boolean step=game.botStep(i->true,BotDifficulty.HARD,k);
                check(step==control.botStep(i->true,BotDifficulty.HARD,k),"strategy unaffected by record");
                if(!step){game.tick(game.deadline());control.tick(control.deadline());}
                if(game.result()!=null&&game.result()!=before)finished++;
            }
            check(game.phase()==Game.Phase.FINAL&&control.phase()==Game.Phase.FINAL,"recorded full match reaches final");
            var document=record.document(game,Instant.EPOCH);
            var names=(List<?>)document.get("name");var log=(List<?>)document.get("log");var scores=(List<?>)document.get("sc");
            check(names.getFirst().equals(players.get(east))&&log.size()==finished,"initial dealer stays index zero and each hand exported once");
            for(int s=0;s<4;s++)check(scores.get(2*s).equals(game.seat((east+s)%4).points()),"export final points match game");
            for(var entry:log){
                var hand=(List<?>)entry;
                check(hand.size()==17,"Tenhou hand has 17 fields");
                for(int s=0;s<4;s++){
                    check(((List<?>)hand.get(4+3*s)).size()==13,"starting hand snapshot has thirteen tiles");
                    var draw=(List<?>)hand.get(5+3*s);var discard=(List<?>)hand.get(6+3*s);
                    for(var action:draw)if(action instanceof String call)coverage.add(call.replaceAll("[0-9]",""));
                    for(var action:discard)if(action instanceof String move)coverage.add(move.replaceAll("[0-9]",""));
                }
                var end=(List<?>)hand.getLast();
                if(end.getFirst().equals("和了")){
                    check(end.size()>=3&&end.size()%2==1,"each win has independent transfers and a scoring row");
                    for(int i=1;i<end.size();i+=2){
                        check(((List<?>)end.get(i)).size()==4,"per-win delta for all four seats");
                        var detail=(List<?>)end.get(i+1);
                        coverage.add(detail.get(0).equals(detail.get(1))?"tsumo":"ron");
                        check(detail.size()>4,"includes payment and yaku");
                    }
                }
            }
        }
        check(coverage.containsAll(List.of("c","p","r","tsumo","ron")),"real matches cover both wins, calls, and riichi: "+coverage);
    }

    private static void archive(){
        try{
            Path dir=Files.createTempDirectory("riichi-archive-test-");
            try{
                Path folder=RecordArchive.prepare(dir);
                check(folder.getFileName().toString().equals("riichi game record"),"exact directory name");
                Files.writeString(folder.resolve("unrelated.json"),"{}");
                for(int i=0;i<13;i++)RecordArchive.write(dir,Instant.EPOCH,"{\"test\":"+i+"}");
                try(var files=Files.list(folder)){
                    var records=files.filter(p->p.getFileName().toString().startsWith("riichi-")).sorted().toList();
                    check(records.size()==10&&Files.readString(records.getFirst()).equals("{\"test\":3}")
                        &&Files.readString(records.getLast()).equals("{\"test\":12}"),"keep the ten newest, including same-timestamp matches");
                }
                check(Files.isRegularFile(folder.resolve("unrelated.json")),"keep unrelated files");
            }finally{
                try(var files=Files.walk(dir)){for(var p:files.sorted(Comparator.reverseOrder()).toList())Files.delete(p);}
            }
        }catch(IOException e){throw new AssertionError("archive test",e);}
    }
}
