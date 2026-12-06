package cl.duocuc.reportes.repository;

import cl.duocuc.reportes.model.Adjunto;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface AdjuntoRepository extends JpaRepository<Adjunto, Long> {

    List<Adjunto> findByMensajeIdIn(Collection<Long> mensajeIds);
}
