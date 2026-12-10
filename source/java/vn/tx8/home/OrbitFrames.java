package vn.tx8.home;

/**36 registered CGI views, nominal10-degree spacing. Original12 resources are reused. */
final class OrbitFrames {
    private OrbitFrames(){}
    static final int COUNT=36,STEP=10;
    static final String PREFIX="mg_hs_orbit_",DENSE_PREFIX=PREFIX+"dense_";
    static int wrap(int frame){return (frame%COUNT+COUNT)%COUNT;}
    static int angle(int frame){return wrap(frame)*STEP;}
    static String asset(int frame){int normalized=wrap(frame);return normalized%3==0?String.format(java.util.Locale.ROOT,PREFIX+"%02d",normalized/3):String.format(java.util.Locale.ROOT,DENSE_PREFIX+"%03d",angle(normalized));}
    static int index(String asset){
        int index=asset.startsWith(DENSE_PREFIX)?Integer.parseInt(asset.substring(DENSE_PREFIX.length()))/STEP:Integer.parseInt(asset.substring(PREFIX.length()))*3;
        if(index<0||index>=COUNT||!asset(index).equals(asset))throw new IllegalArgumentException("Invalid orbit frame: "+asset);
        return index;
    }
    static final int[][] BOUNDS={
        {493,364,1043,840},
        {379,251,1148,831},
        {298,243,1265,873},
        {175,242,1360,887},
        {107,257,1417,899},
        {84,271,1469,896},
        {84,271,1465,895},
        {75,265,1480,845},
        {81,265,1465,848},
        {66,256,1471,846},
        {59,244,1472,860},
        {128,236,1430,878},
        {81,239,1464,876},
        {243,200,1321,874},
        {352,200,1174,857},
        {367,198,1180,854},
        {358,190,1177,863},
        {299,121,1213,922},
        {292,108,1242,944},
        {388,250,1121,865},
        {353,252,1180,864},
        {381,252,1136,865},
        {198,266,1323,870},
        {174,268,1364,867},
        {141,269,1394,872},
        {114,258,1448,870},
        {97,258,1473,836},
        {107,255,1455,832},
        {94,262,1461,845},
        {99,263,1457,868},
        {103,266,1461,879},
        {129,219,1433,880},
        {144,213,1417,879},
        {145,212,1417,887},
        {391,240,1162,861},
        {393,211,1158,861}
    };
}
