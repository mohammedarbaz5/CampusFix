package com.campusfix;

import java.io.IOException;
import java.util.*;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/evidence")
public class EvidenceController {
    private final JdbcTemplate db;
    private final AiSimilarityClient ai;
    EvidenceController(JdbcTemplate db,AiSimilarityClient ai) { this.db = db; this.ai=ai; }
    static String digest(byte[] bytes) {
        try { return HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(bytes)); }
        catch(java.security.NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }

    @PostMapping
    Map<String,Object> upload(@RequestParam MultipartFile file, @AuthenticationPrincipal User actor) throws IOException {
        byte[] bytes = file.getBytes();
        String type;
        if (bytes.length > 12 && bytes[0]==-1 && bytes[1]==-40 && bytes[2]==-1) type = "image/jpeg";
        else if (bytes.length > 12 && Arrays.equals(Arrays.copyOf(bytes,8),HexFormat.of().parseHex("89504e470d0a1a0a")))
            type = "image/png";
        else if (bytes.length > 12 && new String(bytes,0,4,java.nio.charset.StandardCharsets.US_ASCII).equals("RIFF")
                && new String(bytes,8,4,java.nio.charset.StandardCharsets.US_ASCII).equals("WEBP")) type = "image/webp";
        else throw ApiError.bad("Upload a JPEG, PNG or WebP image.");
        UUID id = UUID.randomUUID();
        String name = Objects.requireNonNullElse(file.getOriginalFilename(),"evidence");
        if (name.length()>255) throw ApiError.bad("File name too long.");
        db.update("insert into campus_evidence(id,owner_id,filename,media_type,content,original_sha256,difference_hash) values(?,?,?,?,?,?,?)",
            id,actor.id,name,type,bytes,digest(bytes),ai.fingerprint(bytes));
        return Map.of("key",id,"url","/evidence/"+id,"name",name,"type",type,"size",bytes.length);
    }

    @GetMapping("/{id}")
    ResponseEntity<byte[]> download(@PathVariable UUID id,@AuthenticationPrincipal User actor) {
        return db.query("""
            select e.*,c.reporter,c.assignee,c.department from campus_evidence e
            left join campus_complaints c on c.id=e.complaint_id where e.id=?
            """, (rs,n) -> {
                if (!actor.id.equals(rs.getObject("owner_id",UUID.class)) &&
                    (rs.getString("complaint_id")==null || !ComplaintController.visible(actor,
                        rs.getObject("reporter",UUID.class),rs.getObject("assignee",UUID.class),rs.getString("department"))))
                    throw ApiError.missing();
                return ResponseEntity.ok().contentType(MediaType.parseMediaType(rs.getString("media_type")))
                    .cacheControl(CacheControl.noStore()).body(rs.getBytes("content"));
            },id).stream().findFirst().orElseThrow(ApiError::missing);
    }
}
