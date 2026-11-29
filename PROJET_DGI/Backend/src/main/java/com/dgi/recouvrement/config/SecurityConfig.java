package com.dgi.recouvrement.config;

import com.dgi.recouvrement.securite.ControleAcces;
import com.dgi.recouvrement.securite.FiltreJwt;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.Arrays;
import java.util.List;

/**
 * Sécurité de l'API :
 * - connexion par jeton JWT (aucune session gardée par le serveur, le jeton expire) ;
 * - espace contribuable réservé au rôle CONTRIBUABLE, espace DGI aux agents et chefs de centre ;
 * - les actions de pilotage (import banque, création d'agent) au chef de centre ;
 * - périmètre (son NIF, son centre) vérifié par ControleAcces.
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig implements WebMvcConfigurer {

    @Value("${app.cors.allowed-origins}")
    private String allowedOrigins;

    private final FiltreJwt filtreJwt;
    private final ControleAcces controleAcces;

    public SecurityConfig(FiltreJwt filtreJwt, ControleAcces controleAcces) {
        this.filtreJwt = filtreJwt;
        this.controleAcces = controleAcces;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            .cors(cors -> cors.configurationSource(corsConfigurationSource()))
            .csrf(csrf -> csrf.disable())
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                .requestMatchers("/api/auth/contribuable/**", "/api/auth/dgi/login").permitAll()
                .requestMatchers("/api/auth/dgi/register").hasRole("CHEF_CENTRE")
                .requestMatchers("/api/contribuable/aide/parametres").permitAll()
                .requestMatchers("/api/contribuable/**").hasRole("CONTRIBUABLE")
                .requestMatchers("/api/dgi/guichet/import-banque").hasRole("CHEF_CENTRE")
                .requestMatchers("/api/dgi/relances/mises-en-demeure").hasRole("CHEF_CENTRE")
                .requestMatchers("/api/dgi/**").hasAnyRole("AGENT", "CHEF_CENTRE")
                .anyRequest().denyAll())
            .exceptionHandling(e -> e
                .authenticationEntryPoint((req, rep, ex) -> json(rep, 401, "Session expirée ou absente : reconnectez-vous."))
                .accessDeniedHandler((req, rep, ex) -> json(rep, 403, "Accès réservé : votre rôle ne permet pas cette action.")))
            .addFilterBefore(filtreJwt, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(controleAcces).addPathPatterns("/api/contribuable/**", "/api/dgi/**");
    }

    private static void json(jakarta.servlet.http.HttpServletResponse rep, int statut, String message) throws java.io.IOException {
        rep.setStatus(statut);
        rep.setContentType("application/json;charset=UTF-8");
        rep.getWriter().write("{\"message\":\"" + message + "\"}");
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOriginPatterns(Arrays.asList(allowedOrigins.split(",")));
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));
        config.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }
}
