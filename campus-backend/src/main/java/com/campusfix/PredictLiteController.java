package com.campusfix;

import java.util.*;
import com.campusfix.PredictLiteService.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/predict-lite")
class PredictLiteController {
    private final PredictLiteService service;
    PredictLiteController(PredictLiteService service) { this.service=service; }

    private PredictLiteQuery filters(User user, MultiValueMap<String,String> params, String... extras) {
        if (params.values().stream().anyMatch(values->values.size()!=1)) throw ApiError.bad("Use each filter once.");
        return service.query(user,params.toSingleValueMap(),extras);
    }

    @GetMapping("/overview")
    Overview overview(@AuthenticationPrincipal User user,@RequestParam MultiValueMap<String,String> params) {
        return service.overview(filters(user,params));
    }

    @GetMapping("/trends")
    ComplaintTrend.Series trends(@AuthenticationPrincipal User user,@RequestParam MultiValueMap<String,String> params) {
        return service.trends(filters(user,params));
    }

    @GetMapping("/departments")
    List<Department> departments(@AuthenticationPrincipal User user,@RequestParam MultiValueMap<String,String> params) {
        return service.departments(filters(user,params));
    }

    @GetMapping("/frequency")
    List<ComplaintAnalysisRepository.Frequency> frequency(@AuthenticationPrincipal User user,
                                                        @RequestParam MultiValueMap<String,String> params) {
        return service.frequency(filters(user,params,"page","size","level"));
    }

    @GetMapping("/{section:hotspots|recurring-issues|recommendations}")
    Page<PreventiveRecommendation> list(@AuthenticationPrincipal User user,@PathVariable String section,
                                        @RequestParam MultiValueMap<String,String> params) {
        return service.list(filters(user,params,"page","size","sort","risk","q"),section);
    }

    @GetMapping("/{section:hotspots|recommendations}/{id}")
    Detail detail(@AuthenticationPrincipal User user,@PathVariable String section,@PathVariable String id,
                  @RequestParam MultiValueMap<String,String> params) {
        return service.detail(filters(user,params,"page","size"),id,section.equals("hotspots"));
    }

    record Review(@NotBlank @Size(max=160) String version,
                  @NotNull @Pattern(regexp="ACKNOWLEDGED|REVIEWED|DISMISSED") String status,
                  @Size(max=500) String reason) {}

    @PostMapping("/recommendations/{id}/review")
    PreventiveRecommendation review(@AuthenticationPrincipal User user,@PathVariable String id,
                                     @Valid @RequestBody Review request) {
        return service.review(user,id,request.version(),request.status(),request.reason());
    }
}
