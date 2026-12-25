package riichi.mahjong.rules;

/** Table-local meters; Y is up, the viewer sits on the +Z edge. */
public final class BoardGeometry {
    private BoardGeometry() {}
    public static final double TILE_SCALE=1.11;
    public static final double W=.091*TILE_SCALE, L=.143*TILE_SCALE, T=.050*TILE_SCALE, STEP=.098*TILE_SCALE;
    public static final double PUBLIC_W=.105*TILE_SCALE, PUBLIC_L=.158*TILE_SCALE;
    public static final double RIVER_Y=.012, RIVER_MARKER_HEIGHT=.008;
    public static final double WALL_STEP=.104;
    public static final double MELD_GAP=.005, MELD_GROUP_GAP=.012, MELD_RIGHT=1.286;
    public static double meldWidth(boolean sideways){return sideways?L:W;}
    public static Box meldTile(double right,int side,int face,boolean sideways,boolean stacked){
        return tile(right-meldWidth(sideways)/2,stacked?T:0,MELD_Z,side,face,false,sideways,-1);
    }
    // Shift the three neighboring rows together to preserve the sightline and hitboxes between them.
    public static final double EDGE_INSET=.035;
    public static final double HAND_LEFT=-.91, HAND_Z=1.243-EDGE_INSET, MELD_Z=1.253;
    public static final double WALL_Z=1.024, CONTROL_Z=1.136, CONTROL_Y=.113, CONTROL_DEPTH=.054;
    public static Box actionControl(int side,int index,int count,boolean alert){
        double step=Math.min(.49,2.20/count);
        double x=(index-(count-1)*.5)*step;
        return new Box(rot(new V(x,CONTROL_Y,CONTROL_Z),side),step-.018,.030,CONTROL_DEPTH,side,alert?43:40,false,-1);
    }
    public record V(double x,double y,double z){
        public V plus(V o){return new V(x+o.x,y+o.y,z+o.z);}
        public V sub(V o){return new V(x-o.x,y-o.y,z-o.z);}
        public V mul(double v){return new V(x*v,y*v,z*v);}
        public double dot(V o){return x*o.x+y*o.y+z*o.z;}
        public V cross(V o){return new V(y*o.z-z*o.y,z*o.x-x*o.z,x*o.y-y*o.x);}
        public V unit(){return mul(1/Math.sqrt(dot(this)));}
    }
    public record Box(V at,double w,double h,double l,int rotation,int face,boolean standing,int hand){
        public V vertex(double x,double y,double z){return at.plus(rot(new V((x-.5)*w,y*h,(z-.5)*l),rotation));}
        public double hit(V origin,V ray){
            V o=rot(origin.sub(at),-rotation),d=rot(ray,-rotation);
            double min=0,max=Double.POSITIVE_INFINITY;
            double[] starts={o.x,o.y,o.z}, steps={d.x,d.y,d.z}, lo={-w/2,0,-l/2}, hi={w/2,h,l/2};
            for(int k=0;k<3;k++){
                double start=starts[k],step=steps[k];
                if(Math.abs(step)<1e-9){if(start<lo[k]||start>hi[k])return Double.POSITIVE_INFINITY;continue;}
                double a=(lo[k]-start)/step,b=(hi[k]-start)/step;
                min=Math.max(min,Math.min(a,b));max=Math.min(max,Math.max(a,b));
                if(min>max)return Double.POSITIVE_INFINITY;
            }
            return min;
        }
    }
    public static V rot(V p,int quarter){return switch(Math.floorMod(quarter,4)){
        case 1->new V(p.z,p.y,-p.x);case 2->new V(-p.x,p.y,-p.z);case 3->new V(-p.z,p.y,p.x);default->p;
    };}
    public static int side(int seat,int seats){return seats==3&&seat==2?3:seat;}
    public static final double MENU_Z=1.397, MENU_DEPTH=.078;
    public static final double RESULT_BOARD_Z=.18, RESULT_BOARD_DEPTH=.034;
    public static Box menuControl(int side,int index,int count){
        Box b=actionControl(side,index,count,false);
        V p=rot(b.at(),-side);
        return new Box(rot(new V(p.x,.045,MENU_Z),side),b.w,.028,MENU_DEPTH,side,40,false,-1);
    }
    public static Box uprightControl(int side,int index,int count,boolean alert){
        Box b=actionControl(side,index,count,alert);
        V p=rot(b.at(),-side);
        return new Box(rot(new V(p.x,.175,p.z),side),b.w,.143,.041,side,b.face,false,-1);
    }
    public static Box callTileIcon(Box card,int index,int count,int face){
        double size=Math.min(1,(card.w-.018)/(.062*count-.008));
        double x=(index-(count-1)/2.0)*.062*size;
        double depth=.021*size;
        V at=card.at.plus(rot(new V(x,.011,card.l/2+depth/2+.003),card.rotation));
        return new Box(at,.054*size,.074*size,depth,card.rotation,face,true,-1);
    }
    public static Box tile(double x,double y,double z,int side,int face,boolean standing,boolean sideways,int hand){
        return new Box(rot(new V(x,y,z),side),W,standing?L:T,standing?T:L,side+(sideways?1:0),face,standing,hand);
    }
    public static Box wall(int slot,int seats,int dealer,int face){
        int stacks=seats==3?18:17, stack=slot/2;
        int seat=(dealer+stack/stacks)%seats;
        double x=(stack%stacks-(stacks-1)/2d)*WALL_STEP;
        // Stack drains top then bottom; even slots are top.
        return tile(x,slot%2==0?T:0,WALL_Z,side(seat,seats),face,false,false,-1);
    }
    public static Box hand(int side,int index,boolean drawn,int face,boolean own,boolean flat){
        return tile(HAND_LEFT+(index+(drawn?1:0))*STEP,0,HAND_Z,side,face,!flat,false,own?index:-1);
    }
    public static Box river(int index,int length,int reach,int sidewaysIndex,int side,int face){
        int rows=Math.max(3,(length+5)/6),row=index/6;
        double step=.125;
        // Reserve space at the corners for the perpendicular river and at the outside for the wall.
        double rowStep=.334/(rows-1),l=Math.min(Math.min(PUBLIC_L,.154),rowStep-.008);
        boolean sideways=index==sidewaysIndex;
        boolean rotatedRow=sidewaysIndex>=0&&sidewaysIndex/6==row;
        double extra=rotatedRow?Math.max(0,l-PUBLIC_W):0;
        double x=(index%6-2.5)*step-extra/2;
        if(sideways)x+=extra/2;else if(rotatedRow&&index>sidewaysIndex)x+=extra;
        return new Box(rot(new V(x,RIVER_Y+(index==reach?RIVER_MARKER_HEIGHT:0),.471+row*rowStep),side),
            sideways?Math.min(PUBLIC_W,rowStep-.008):PUBLIC_W,.059*TILE_SCALE,l,side+(sideways?1:0),face,false,-1);
    }
}
