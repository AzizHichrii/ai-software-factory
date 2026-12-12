package com.company.aifactory.spec;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "architectures")
@Getter
@Setter
public class Architecture extends SpecDocument {
    /** Mermaid component diagram. */
    @Column(name = "diagram_source", columnDefinition = "text")
    private String diagramSource;
}
