

package com.unicauca.lisw2t2g08.auth.application.port.out;

public interface  IPasswordHasher {
    String hash(String password);
    boolean matches(String password, String hashedPassword);
}