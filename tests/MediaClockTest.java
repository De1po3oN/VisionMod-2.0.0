package com.visionmod;

public final class MediaClockTest {
    private static long t(long ms){return ms*1_000_000L;}
    public static void main(String[] args) {
        var clock=new MediaClock();
        int worst=0;
        for(double rate:new double[]{.5,1,1.25,2}){
            clock.observe(10000,0,rate,false);
            int[] jitter={0,25,-45,31,12,-22,44,6,-40};
            for(int i=1;i<=1500;i++){
                long now=t(200L*i),exact=10000+Math.round(200*i*rate);
                long before=clock.position(now);
                clock.observe(exact+jitter[i%jitter.length],now,rate,true);
                assert clock.position(now)==before:"A small clock correction rewound the song";
                assert clock.position(now+t(1))>=before;
                worst=Math.max(worst,(int)Math.abs(clock.position(now)-exact));
            }
        }
        assert worst<35:worst;
        for(int interval:new int[]{1000,2000,3000,5000}){
            clock.observe(10000,0,1,false);
            for(int ms=200;ms<interval*5;ms+=200){
                long raw=10000+(ms/interval)*interval;
                clock.observe(raw,t(ms),1,true);
                if(ms>=interval)assert clock.position(t(ms))==10000+ms:"stalled at "+interval+" ms, "+ms;
            }
            clock.observe(90000,t(30000),1,true);
            assert clock.position(t(30000))==90000:"forward seek";
            clock.observe(100,t(30200),1,true);
            assert clock.position(t(30200))==100:"backward seek";
            clock.observe(90100,t(30100),1,true);
            assert clock.position(t(30200))==100:"old observation replaced seek";
            clock.observe(300,t(30400),1.5,true);
            assert clock.position(t(30500))==450:"playback speed change";
        }
        var enhanced=LrcTimeline.parse("[offset:-100]\n[00:01.00]<00:01.730>Раз <00:02.1>два\n[00:03.00]");
        assert enhanced.at(1629)==null && "Раз два".equals(enhanced.at(1630)) && enhanced.at(2900).isEmpty();
        var repeated=LrcTimeline.parse("[00:01][00:08]<00:02>Повтор");
        assert repeated.cue(1000)==1000 && repeated.cue(8000)==8000;
        System.out.println("PASS: virtual clock, 6000 jittered polls, 4 speeds, worst drift "+worst+" ms, 1–5 s updates, seeks and first syllable");
    }
}
