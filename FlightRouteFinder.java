package com.harini.flightroute;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.Executors;

/** Flight Route & Layover Finder — JDK-only HTTP server and time-zone-aware itinerary engine. */
public class FlightRouteFinder {
    private static final DateTimeFormatter INPUT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final DateTimeFormatter DISPLAY = DateTimeFormatter.ofPattern("dd MMM yyyy HH:mm z");
    private static final Map<String, Airport> AIRPORTS = new LinkedHashMap<>();
    static {
        add("DEL","Delhi","Asia/Kolkata"); add("BOM","Mumbai","Asia/Kolkata"); add("MAA","Chennai","Asia/Kolkata");
        add("BLR","Bengaluru","Asia/Kolkata"); add("HYD","Hyderabad","Asia/Kolkata"); add("CCU","Kolkata","Asia/Kolkata");
        add("DXB","Dubai","Asia/Dubai"); add("AUH","Abu Dhabi","Asia/Dubai"); add("DOH","Doha","Asia/Qatar");
        add("SIN","Singapore","Asia/Singapore"); add("KUL","Kuala Lumpur","Asia/Kuala_Lumpur"); add("BKK","Bangkok","Asia/Bangkok");
        add("HKG","Hong Kong","Asia/Hong_Kong"); add("NRT","Tokyo","Asia/Tokyo"); add("ICN","Seoul","Asia/Seoul");
        add("LHR","London","Europe/London"); add("CDG","Paris","Europe/Paris"); add("FRA","Frankfurt","Europe/Berlin");
        add("AMS","Amsterdam","Europe/Amsterdam"); add("IST","Istanbul","Europe/Istanbul"); add("JFK","New York","America/New_York");
        add("EWR","Newark","America/New_York"); add("LAX","Los Angeles","America/Los_Angeles"); add("SFO","San Francisco","America/Los_Angeles");
        add("ORD","Chicago","America/Chicago"); add("YYZ","Toronto","America/Toronto"); add("SYD","Sydney","Australia/Sydney");
        add("MEL","Melbourne","Australia/Melbourne"); add("CPT","Cape Town","Africa/Johannesburg"); add("JNB","Johannesburg","Africa/Johannesburg");
    }
    private static void add(String code,String city,String zone){ AIRPORTS.put(code,new Airport(code,city,ZoneId.of(zone))); }
    record Airport(String code,String city,ZoneId zone) {}
    record FlightLeg(String flight,String from,String to,ZonedDateTime departure,ZonedDateTime arrival) {
        FlightLeg { if(from.equals(to)) throw new InvalidItineraryException("Flight "+flight+": origin and destination cannot be the same"); if(!arrival.toInstant().isAfter(departure.toInstant())) throw new InvalidItineraryException("Flight "+flight+": arrival must be after departure"); }
        Duration duration(){ return Duration.between(departure.toInstant(),arrival.toInstant()); }
    }
    record Layover(String airport,Duration gap,String category,boolean overnight) {}
    static class InvalidItineraryException extends RuntimeException { InvalidItineraryException(String m){super(m);} }
    static class Itinerary {
        final List<FlightLeg> legs; final List<Layover> layovers;
        Itinerary(List<FlightLeg> input){
            if(input.isEmpty()) throw new InvalidItineraryException("The itinerary has no flight legs");
            if(input.size()>12) throw new InvalidItineraryException("Please enter no more than 12 flight legs");
            legs=List.copyOf(input); List<Layover> gaps=new ArrayList<>();
            for(int i=0;i<legs.size()-1;i++){
                FlightLeg a=legs.get(i),b=legs.get(i+1);
                if(!a.to().equals(b.from())) throw new InvalidItineraryException("Leg "+(i+1)+" arrives at "+a.to()+" but leg "+(i+2)+" departs from "+b.from());
                Duration gap=Duration.between(a.arrival().toInstant(),b.departure().toInstant());
                if(gap.isNegative()) throw new InvalidItineraryException("Leg "+(i+2)+" departs before leg "+(i+1)+" arrives");
                boolean overnight=!a.arrival().toLocalDate().equals(b.departure().toLocalDate());
                gaps.add(new Layover(a.to(),gap,classify(gap),overnight));
            }
            layovers=List.copyOf(gaps);
        }
        Duration flightTime(){return legs.stream().map(FlightLeg::duration).reduce(Duration.ZERO,Duration::plus);}
        Duration layoverTime(){return layovers.stream().map(Layover::gap).reduce(Duration.ZERO,Duration::plus);}
        Duration totalDuration(){return Duration.between(legs.get(0).departure().toInstant(),legs.get(legs.size()-1).arrival().toInstant());}
        boolean isConsistent(){return totalDuration().equals(flightTime().plus(layoverTime()));}
        String route(){List<String> r=new ArrayList<>();r.add(legs.get(0).from());for(FlightLeg l:legs)r.add(l.to());return String.join(" → ",r);}
        List<String> warnings(){List<String>w=new ArrayList<>();for(Layover l:layovers){if(l.category().equals("TIGHT"))w.add("Tight connection at "+l.airport()+" ("+format(l.gap())+"): risk of missing the next flight");if(l.category().equals("LONG"))w.add("Long layover at "+l.airport()+" ("+format(l.gap())+")");if(l.overnight())w.add("Layover at "+l.airport()+" crosses midnight local time");}return w;}
    }
    private static String classify(Duration d){long m=d.toMinutes();return m<60?"TIGHT":m>=360?"LONG":"OK";}
    private static String format(Duration d){long mins=d.toMinutes();return (mins/60)+"h "+String.format(Locale.ROOT,"%02dm",mins%60);}
    private static ZonedDateTime parseTime(String raw,String code,int line,String flight){
        try { LocalDateTime local=LocalDateTime.parse(raw.trim(),INPUT); return local.atZone(AIRPORTS.get(code).zone()); }
        catch(DateTimeParseException ex){throw new InvalidItineraryException("Line "+line+": date/time must look like 2026-12-05 06:00 (yyyy-MM-dd HH:mm)");}
    }
    static Itinerary parseItinerary(String input){
        List<FlightLeg> legs=new ArrayList<>();String[] lines=input.split("\\r?\\n");int lineNo=0;
        for(String raw:lines){lineNo++;String line=raw.trim();if(line.isEmpty()||line.startsWith("#"))continue;String[] p=line.split(",",-1);if(p.length!=5)throw new InvalidItineraryException("Line "+lineNo+": expected 5 fields (flight,from,to,departure,arrival)");
            String flight=p[0].trim().toUpperCase(Locale.ROOT),from=p[1].trim().toUpperCase(Locale.ROOT),to=p[2].trim().toUpperCase(Locale.ROOT);
            if(flight.isEmpty())throw new InvalidItineraryException("Line "+lineNo+": flight number is required");
            if(!AIRPORTS.containsKey(from))throw new InvalidItineraryException("Line "+lineNo+": unknown airport code '"+from+"'");
            if(!AIRPORTS.containsKey(to))throw new InvalidItineraryException("Line "+lineNo+": unknown airport code '"+to+"'");
            ZonedDateTime dep=parseTime(p[3],from,lineNo,flight),arr=parseTime(p[4],to,lineNo,flight);
            try{legs.add(new FlightLeg(flight,from,to,dep,arr));}catch(InvalidItineraryException e){throw new InvalidItineraryException("Line "+lineNo+": "+e.getMessage());}
        }
        return new Itinerary(legs);
    }
    private static String esc(String s){return s.replace("\\","\\\\").replace("\"","\\\"").replace("\n","\\n").replace("\r","\\r");}
    private static String json(Itinerary it){
        StringBuilder b=new StringBuilder("{\"ok\":true,\"route\":\"").append(esc(it.route())).append("\",\"legs\":[");
        for(int i=0;i<it.legs.size();i++){FlightLeg l=it.legs.get(i);if(i>0)b.append(',');b.append("{\"flight\":\"").append(esc(l.flight())).append("\",\"from\":\"").append(l.from()).append("\",\"to\":\"").append(l.to()).append("\",\"departure\":\"").append(esc(DISPLAY.format(l.departure()))).append("\",\"arrival\":\"").append(esc(DISPLAY.format(l.arrival()))).append("\",\"duration\":\"").append(format(l.duration())).append("\"}");}
        b.append("],\"layovers\":[");for(int i=0;i<it.layovers.size();i++){Layover l=it.layovers.get(i);if(i>0)b.append(',');b.append("{\"airport\":\"").append(l.airport()).append("\",\"duration\":\"").append(format(l.gap())).append("\",\"minutes\":").append(l.gap().toMinutes()).append(",\"category\":\"").append(l.category()).append("\",\"overnight\":").append(l.overnight()).append("}");}
        b.append("],\"totals\":{\"journey\":\"").append(format(it.totalDuration())).append("\",\"flight\":\"").append(format(it.flightTime())).append("\",\"ground\":\"").append(format(it.layoverTime())).append("\"},\"consistent\":").append(it.isConsistent()).append(",\"warnings\":[");for(int i=0;i<it.warnings().size();i++){if(i>0)b.append(',');b.append('\"').append(esc(it.warnings().get(i))).append('\"');}return b.append("]}").toString();
    }
    private static void send(HttpExchange x,int status,String type,String body)throws IOException{byte[] bytes=body.getBytes(StandardCharsets.UTF_8);x.getResponseHeaders().set("Content-Type",type+"; charset=utf-8");x.getResponseHeaders().set("Cache-Control","no-store");x.getResponseHeaders().set("X-Content-Type-Options","nosniff");x.sendResponseHeaders(status,bytes.length);try(var out=x.getResponseBody()){out.write(bytes);}}
    private static String readBody(HttpExchange x)throws IOException{return new String(x.getRequestBody().readAllBytes(),StandardCharsets.UTF_8);}
    public static void main(String[] args)throws Exception{
        int port=Integer.parseInt(System.getenv().getOrDefault("PORT","8080"));HttpServer server=HttpServer.create(new InetSocketAddress(port),0);
        server.createContext("/",x->{try{if(!x.getRequestMethod().equals("GET")){send(x,405,"application/json","{\"ok\":false,\"error\":\"Method not allowed\"}");return;}if(!x.getRequestURI().getPath().equals("/")){send(x,404,"text/plain","Not found");return;}try(var in=FlightRouteFinder.class.getResourceAsStream("/public/index.html")){if(in==null){send(x,500,"text/plain","UI resource missing");return;}send(x,200,"text/html",new String(in.readAllBytes(),StandardCharsets.UTF_8));}}catch(Exception e){try{send(x,500,"text/plain","Server error");}catch(Exception ignored){}}});
        server.createContext("/api/route",x->{try{if(!x.getRequestMethod().equals("POST")){send(x,405,"application/json","{\"ok\":false,\"error\":\"Use POST\"}");return;}try{send(x,200,"application/json",json(parseItinerary(readBody(x))));}catch(InvalidItineraryException e){send(x,400,"application/json","{\"ok\":false,\"error\":\""+esc(e.getMessage())+"\"}");}}catch(Exception e){try{send(x,500,"application/json","{\"ok\":false,\"error\":\"Unexpected server error\"}");}catch(Exception ignored){}}});
        server.createContext("/api/airports",x->{try{if(!x.getRequestMethod().equals("GET")){send(x,405,"application/json","{\"ok\":false,\"error\":\"Use GET\"}");return;}StringBuilder b=new StringBuilder("[" );for(Airport a:AIRPORTS.values()){if(b.length()>1)b.append(',');b.append("{\"code\":\"").append(a.code()).append("\",\"city\":\"").append(esc(a.city())).append("\",\"zone\":\"").append(esc(a.zone().getId())).append("\"}");}send(x,200,"application/json",b.append(']').toString());}catch(Exception e){try{send(x,500,"application/json","[]");}catch(Exception ignored){}}});
        server.setExecutor(Executors.newCachedThreadPool());server.start();System.out.println("Flight Route & Layover Finder running at http://localhost:"+port);System.out.println("API: POST /api/route | GET /api/airports");
    }
}