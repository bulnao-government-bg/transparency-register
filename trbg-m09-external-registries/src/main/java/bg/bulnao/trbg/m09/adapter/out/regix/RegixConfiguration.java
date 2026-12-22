package bg.bulnao.trbg.m09.adapter.out.regix;

import bg.bulnao.trbg.m09.port.out.RegixCallLogPort;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Свързва {@link RegixProperties} и — само при {@code trbg.regix.mode} различен
 * от {@code mock} — създава {@link RegixClient} (изисква реален keystore).
 */
@Configuration
@EnableConfigurationProperties(RegixProperties.class)
class RegixConfiguration {

    @Bean
    @ConditionalOnExpression("!'${trbg.regix.mode:mock}'.equalsIgnoreCase('mock')")
    RegixClient regixClient(RegixProperties props, RegixCallLogPort callLog) {
        return RegixClient.create(props, callLog);
    }
}
