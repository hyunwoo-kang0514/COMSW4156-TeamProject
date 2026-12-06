package com.studymate.repository;

import com.studymate.domain.Student;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** JPA repository for {@link Student} records and API-key lookups. */
public interface StudentRepository extends JpaRepository<Student, Long> {

  boolean existsByApiKey(String apiKey);

  boolean existsByStudentId(String studentId);

  // AI-generated (OpenAI Codex), reviewed by Kevin Chuang: identify the constrained column.
  @Query(
      value = """
          SELECT COUNT(*) = 1 AND COALESCE(MIN(k.column_name) = 'student_id', FALSE)
          FROM information_schema.table_constraints t
          JOIN information_schema.key_column_usage k
            USING (constraint_catalog, constraint_schema, constraint_name, table_catalog,
                   table_schema, table_name)
          WHERE t.table_schema = CURRENT_SCHEMA AND t.table_name = 'student'
            AND t.constraint_type = 'UNIQUE' AND t.constraint_name = :name
          """,
      nativeQuery = true)
  boolean isStudentIdUniqueConstraint(@Param("name") String constraintName);
}
