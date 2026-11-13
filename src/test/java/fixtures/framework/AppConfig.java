package fixtures.framework;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** The class annotation comes before the @Bean method annotation: annotation:Configuration. */
@Configuration
public class AppConfig {

    @Bean
    public Clock clock() {
        return new Clock();
    }
}
