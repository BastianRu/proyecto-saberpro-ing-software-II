package com.unicauca.lisw2t2g08.auditoria.application.port.out;

import java.util.List;

import com.unicauca.lisw2t2g08.auditoria.domain.AccessRecord;

/** Puerto de salida: almacén de los intentos de inicio de sesión. */
public interface IAccessRepository {

    /** @return true si se guardó; false si ya se había procesado un evento con ese identificador. */
    boolean saveIfNew(AccessRecord record);

    /** @return los intentos de ese login, del más antiguo al más reciente. */
    List<AccessRecord> findByUsername(String username);
}
