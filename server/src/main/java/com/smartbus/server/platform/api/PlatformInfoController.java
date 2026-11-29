package com.smartbus.server.platform.api;

import com.smartbus.common.web.ApiResponse;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/platform")
public class PlatformInfoController {

    private final String name;
    private final String version;
    private final String environment;
    private final List<String> modules;

    public PlatformInfoController(
            @Value("${platform.name}") String name,
            @Value("${platform.version}") String version,
            @Value("${platform.environment}") String environment) {
        this.name = name;
        this.version = version;
        this.environment = environment;
        this.modules = List.of(
                "identity", "fleet", "trips", "tracking", "eta", "planner",
                "booking", "payments", "notifications", "feedback", "analytics", "audit"
        );
    }

    @GetMapping("/info")
    public ApiResponse<PlatformInfo> info() {
        return ApiResponse.ok(new PlatformInfo(name, version, environment, modules));
    }

    public record PlatformInfo(String name, String version, String environment, List<String> modules) {
    }
}
