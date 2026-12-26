package com.ecotrack.api;

import com.ecotrack.api.ApiModels.BinRequest;
import com.ecotrack.api.ApiModels.BinResponse;
import com.ecotrack.api.ApiModels.CollectionRequest;
import com.ecotrack.api.ApiModels.CollectionResponse;
import com.ecotrack.api.ApiModels.CollectorResponse;
import com.ecotrack.api.ApiModels.DashboardResponse;
import com.ecotrack.api.ApiModels.FillRequest;
import com.ecotrack.auth.OperatorService;
import com.ecotrack.dashboard.DashboardService;
import com.ecotrack.operations.BinService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api")
public class OperationsController {
    private final BinService bins;
    private final DashboardService dashboard;
    private final OperatorService operators;

    public OperationsController(BinService bins, DashboardService dashboard, OperatorService operators) {
        this.bins = bins;
        this.dashboard = dashboard;
        this.operators = operators;
    }

    @GetMapping("/bins")
    public List<BinResponse> bins() {
        return bins.listBins();
    }

    @PostMapping("/bins")
    public BinResponse addBin(@Valid @RequestBody BinRequest request) {
        return bins.addBin(request);
    }

    @PatchMapping("/bins/{binCode}/fill")
    public BinResponse updateFill(
        @PathVariable String binCode,
        @Valid @RequestBody FillRequest request
    ) {
        return bins.updateFill(binCode, request.fill());
    }

    @PostMapping("/bins/{binCode}/collections")
    public CollectionResponse recordCollection(
        @PathVariable String binCode,
        @Valid @RequestBody CollectionRequest request,
        @AuthenticationPrincipal UserDetails principal
    ) {
        long operatorId = operators.findByEmail(principal.getUsername())
            .orElseThrow(() -> new IllegalStateException("The signed-in operator account was not found."))
            .id();
        return bins.recordCollection(binCode, request, operatorId);
    }

    @GetMapping("/collectors")
    public List<CollectorResponse> collectors() {
        return bins.listCollectors();
    }

    @GetMapping("/collections")
    public List<CollectionResponse> recentCollections(
        @RequestParam(defaultValue = "20") int limit
    ) {
        return bins.recentCollections(limit);
    }

    @GetMapping("/dashboard")
    public DashboardResponse dashboard(@RequestParam(defaultValue = "7d") String range) {
        return dashboard.getDashboard(range);
    }
}
