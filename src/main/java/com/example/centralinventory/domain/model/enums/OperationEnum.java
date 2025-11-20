package com.example.centralinventory.domain.model.enums;

import com.fasterxml.jackson.annotation.JsonProperty;

public enum OperationEnum {
    @JsonProperty("create")
    CREATE,

    @JsonProperty("increment")
    INCREMENT,

    @JsonProperty("decrement")
    DECREMENT;
}
