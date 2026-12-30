package com.campusfix;

import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import com.fasterxml.jackson.databind.*;
import org.springframework.stereotype.Component;

@Component
class AiSimilarityClient {
    private final ObjectMapper mapper;
    private final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofMillis(400)).build();
    AiSimilarityClient(ObjectMapper mapper){this.mapper=mapper;}

    JsonNode request(String operation,Object input) {
        try {
            var req=HttpRequest.newBuilder(URI.create("http://127.0.0.1:8000/api/v1/similarity/"+operation))
                .timeout(Duration.ofSeconds(3)).header("Content-Type","application/json")
                .POST(HttpRequest.BodyPublishers.ofByteArray(mapper.writeValueAsBytes(input))).build();
            var result=http.send(req,HttpResponse.BodyHandlers.ofByteArray());
            if(result.statusCode()==200) return mapper.readTree(result.body());
        } catch(InterruptedException ex) {Thread.currentThread().interrupt();}
          catch(java.io.IOException ex) { /* Optional local service. */ }
        return mapper.createObjectNode();
    }

    String fingerprint(byte[] bytes) {
        if(bytes.length>5*1024*1024) return null;
        var hash=request("image",Map.of("image",bytes)).path("hash").asText("");
        return hash.matches("[0-9a-f]{16}")?hash:localFingerprint(bytes);
    }
    // Avoid full-size allocations when the optional vision service is offline.
    static String localFingerprint(byte[] bytes) {
        try(var input=new javax.imageio.stream.MemoryCacheImageInputStream(new java.io.ByteArrayInputStream(bytes))) {
            var readers=javax.imageio.ImageIO.getImageReaders(input);
            if(!readers.hasNext()) return null;
            var reader=readers.next();
            try {
                reader.setInput(input,true,true);
                int w=reader.getWidth(0), h=reader.getHeight(0);
                if((long)w*h>16_000_000 || w<9 || h<8) return null;
                var param=reader.getDefaultReadParam();
                param.setSourceSubsampling(Math.max(1,w/180),Math.max(1,h/160),0,0);
                var src=reader.read(0,param);
                var small=new java.awt.image.BufferedImage(9,8,java.awt.image.BufferedImage.TYPE_BYTE_GRAY);
                var g=small.createGraphics();
                try {g.drawImage(src.getScaledInstance(9,8,java.awt.Image.SCALE_AREA_AVERAGING),0,0,null);}
                finally {g.dispose();}
                long bits=0;
                int min=255,max=0;
                for(int y=0;y<8;y++) for(int x=0;x<8;x++) {
                    int a=small.getRaster().getSample(x,y,0),b=small.getRaster().getSample(x+1,y,0);
                    min=Math.min(min,Math.min(a,b)); max=Math.max(max,Math.max(a,b));
                    bits=(bits<<1)|(a>b?1:0);
                }
                return max-min<12?null:HexFormat.of().toHexDigits(bits);
            } finally {reader.dispose();}
        } catch(java.io.IOException | RuntimeException invalid) {return null;}
    }
    static String excerpt(String text) {
        String clean=ComplaintSimilarity.safe(text).replaceAll("\\S+@\\S+|\\b\\d{7,}\\b"," ");
        return clean.substring(0,Math.min(900,clean.length()));
    }
}
