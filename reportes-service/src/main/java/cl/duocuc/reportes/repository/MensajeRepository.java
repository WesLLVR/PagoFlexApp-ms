package cl.duocuc.reportes.repository;

import cl.duocuc.reportes.model.Mensaje;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface MensajeRepository extends JpaRepository<Mensaje, Long> {

    List<Mensaje> findByReporteIdOrderByIdAsc(Long reporteId);

    @Query("select m from Mensaje m where m.deSoporte = true and m.id > :despuesDe "
            + "and m.reporteId in (select r.id from Reporte r where r.usuarioId = :usuarioId) order by m.id")
    List<Mensaje> respuestasDeSoporte(@Param("usuarioId") Long usuarioId, @Param("despuesDe") Long despuesDe);
}
