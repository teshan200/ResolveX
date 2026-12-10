package com.resolvex.feedback.qr;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import com.resolvex.feedback.identity.OrgServiceProperties;

@Configuration
@EnableConfigurationProperties({ QrProperties.class, OrgServiceProperties.class })
class QrConfig {

}
