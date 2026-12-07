package com.unicauca.lisw2t2g08.gateway;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

// Punto de entrada del API Gateway: enruta hacia los servicios y cambia el JWT de Keycloak
// por el token interno firmado que los servicios ya verifican.

@SpringBootApplication
public class GatewayApplication {

    public static void main(String[] args) {
        SpringApplication.run(GatewayApplication.class, args);
    }
}
