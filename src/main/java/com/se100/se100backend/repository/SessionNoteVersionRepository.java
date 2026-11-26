package com.se100.se100backend.repository;

import com.se100.se100backend.entity.SessionNoteVersion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface SessionNoteVersionRepository extends JpaRepository<SessionNoteVersion, Integer> {

    @Query("""
            SELECT snv FROM SessionNoteVersion snv
            JOIN FETCH snv.session s
            JOIN FETCH snv.editedBy eb
            WHERE s.sessionId IN :sessionIds
            ORDER BY snv.version DESC
            """)
    List<SessionNoteVersion> findAllBySessionIdsWithDetails(@Param("sessionIds") List<Integer> sessionIds);

    @Query("""
            SELECT snv FROM SessionNoteVersion snv
            JOIN FETCH snv.session s
            JOIN FETCH snv.editedBy eb
            WHERE s.sessionId = :sessionId
            ORDER BY snv.version DESC
            """)
    List<SessionNoteVersion> findAllBySessionIdOrderByVersionDesc(@Param("sessionId") Integer sessionId);
}
