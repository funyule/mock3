package cn.zaink.mock3.application.dto;

import io.swagger.annotations.ApiModel;
import io.swagger.annotations.ApiModelProperty;
import lombok.Data;

/**
 * Enable or disable a project or API.
 */
@Data
@ApiModel("启用状态")
public class EnableDto {

    @ApiModelProperty("1 启用，0 停用")
    private Integer enabled;
}
