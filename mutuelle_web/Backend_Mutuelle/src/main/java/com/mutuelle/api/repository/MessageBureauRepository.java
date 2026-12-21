package com.mutuelle.api.repository;

import com.mutuelle.api.entity.MessageBureau;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;

public interface MessageBureauRepository extends JpaRepository<MessageBureau, String> {

    List<MessageBureau> findByOrderByDateEnvoiDesc(Pageable page);

    List<MessageBureau> findByDateEnvoiAfterOrderByDateEnvoiAsc(LocalDateTime depuis);
}
