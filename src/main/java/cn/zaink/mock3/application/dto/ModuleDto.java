package cn.zaink.mock3.application.dto;

import cn.zaink.mock3.core.pojo.BasePojo;
import io.swagger.annotations.ApiModel;
import io.swagger.annotations.ApiModelProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

/**
 * @author zaink
 **/
@EqualsAndHashCode(callSuper = true)
@SuperBuilder
@ApiModel("模块返回体对象")
@NoArgsConstructor
@AllArgsConstructor
@Data
public class ModuleDto extends BasePojo {
    @ApiModelProperty("名称")
    private String name;
    @ApiModelProperty("服务名")
    private String serviceName;

    @ApiModelProperty("是否发布服务")
    private Integer publishService;

    @ApiModelProperty("项目 URL 前缀")
    private String urlPrefix;

    @ApiModelProperty("是否启用，1 启用 0 停用")
    private Integer enabled;

    @ApiModelProperty("描述")
    private String description;

    @ApiModelProperty("当前用户在该项目上的权限，view 或 edit")
    private String permission;

    @ApiModelProperty("当前用户是否可以修改该项目")
    private Boolean canEdit;
}
