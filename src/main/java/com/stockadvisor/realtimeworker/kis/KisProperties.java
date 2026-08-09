package com.stockadvisor.realtimeworker.kis;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

@Getter
@Setter
@ConfigurationProperties(prefix = "kis")
public class KisProperties {

    private String appKey;
    private String appSecret;
    private String env = "real"; // "real" | "virtual"
    private List<String> watchlist = List.of();
}
