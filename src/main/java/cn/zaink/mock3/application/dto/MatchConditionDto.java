package cn.zaink.mock3.application.dto;

import lombok.Data;

/**
 * One request match condition.
 * location: query, header, or body
 * operator: exact, fuzzy, or regex
 * name: query or header name. For body, empty means the whole body; otherwise a JSON field.
 */
@Data
public class MatchConditionDto {
    private String location;
    private String name;
    private String operator;
    private String value;
}
