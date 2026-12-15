package com.visionmod;

/** Uses monotonic observation times. Read frequency and render FPS do not affect playback. */
final class MediaClock {
    private static final double DEFAULT_HORIZON=1250;
    private long baseNanos,lastChange,raw;
    private double base,rate=1,error,horizon=DEFAULT_HORIZON;
    private boolean repeated;

    private double estimate(long now) {
        double elapsed=Math.max(0,now-baseNanos)/1_000_000.0;
        double played=elapsed*rate;
        // Absorb small changes in player latency gradually, never reversing a cue at a poll.
        double correction=Math.clamp(error*Math.min(1,elapsed/550),-played*.20,played*.20);
        double position=base+played+correction;
        return repeated?Math.min(position,raw+horizon*rate):position;
    }

    long position(long now){return Math.round(estimate(now));}

    void observe(long position,long time,double speed,boolean continuous) {
        if(continuous && time<baseNanos)return;
        if(continuous && speed==rate && position==raw){
            repeated=true;
            return;
        }
        double predicted=estimate(time);
        double elapsed=(time-lastChange)/1_000_000.0;
        double delta=(position-raw)/rate;
        boolean coarse=continuous && repeated && rate==speed && delta>0 &&
            elapsed>=450 && elapsed<=5500 && Math.abs(elapsed-delta)<=350;
        if(coarse){
            // A browser that regularly publishes 2–5 s apart shouldn't stall between samples.
            horizon=Math.clamp(delta+350,DEFAULT_HORIZON,5500);
        } else if(!continuous || position<raw || speed!=rate || Math.abs(position-predicted)>400){
            horizon=DEFAULT_HORIZON;
        } else if(!repeated && elapsed<450){
            horizon=DEFAULT_HORIZON;
        }
        boolean smooth=continuous && position>raw && speed==rate &&
            Math.abs(position-predicted)<=350 && (!repeated || coarse || elapsed<1000);
        base=smooth?predicted:position;
        error=smooth?position-predicted:0;
        baseNanos=lastChange=time;
        raw=position;
        rate=speed;
        repeated=false;
    }
}
