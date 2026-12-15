package com.codeatlas.entity;

public enum RelationshipType {
    EXTENDS,
    IMPLEMENTS,
    FIELD_DEPENDENCY,
    PARAMETER_DEPENDENCY,
    RETURN_DEPENDENCY,
    OBJECT_CREATION,
    METHOD_INVOCATION
}
