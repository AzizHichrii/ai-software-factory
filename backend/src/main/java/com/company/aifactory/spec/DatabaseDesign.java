package com.company.aifactory.spec;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "database_designs")
@Getter
@Setter
public class DatabaseDesign extends SpecDocument {
    @Column(name = "sql_content", columnDefinition = "text")
    private String sqlContent;

    /** Mermaid ER diagram. */
    @Column(name = "erd_source", columnDefinition = "text")
    private String erdSource;
}
