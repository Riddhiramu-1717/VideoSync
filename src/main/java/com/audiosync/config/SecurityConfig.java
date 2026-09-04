package com.audiosync.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
            .csrf(csrf -> csrf.disable())          // disabled so our JSON endpoints work
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(
                    "/",
                    "/app",
                    "/signup.html",
                    "/index.html",
                    "/signup",
                    "/login",
                    "/logout-user",
                    "/rooms",
                    "/ws/**",
                    "/**/*.ogg",
                    "/**/*.mp3",
                    "/**/*.css",
                    "/**/*.js",
                    "/**/*.svg",
                    "/**/*.png",
                    "/**/*.jpg",
                    "/**/*.jpeg",
                    "/**/*.gif",
                    "/**/*.woff",
                    "/**/*.woff2",
                    "/**/*.ttf"
                ).permitAll()
                .anyRequest().authenticated()
            )
            .formLogin(form -> form.disable())     // we handle login ourselves
            .httpBasic(basic -> basic.disable());

        return http.build();
    }
}
