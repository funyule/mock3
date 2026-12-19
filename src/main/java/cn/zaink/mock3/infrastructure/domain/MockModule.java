package cn.zaink.mock3.infrastructure.domain;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

import java.io.Serializable;

/**
 * 模块url
 *
 * @author zaink
 */
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@TableName(value = "mock_module")
@Data
public class MockModule implements Serializable {
    /**
     *
     */
    @TableId(value = "id")
    private Long id;

    @TableField(exist = false)
    private static final long serialVersionUID = 1L;
    /**
     * 模块名
     */
    @TableField(value = "name")
    private String name;
    /**
     * 服务名
     */
    @TableField(value = "service_name")
    private String serviceName;
    /**
     * 是否注册服务
     */
    @TableField("publish_service")
    private Integer publishService;

    /**
     * 项目 Mock 访问前缀，不含斜杠
     */
    @TableField("url_prefix")
    private String urlPrefix;

    /**
     * 1 启用，0 停用
     */
    @TableField("enabled")
    private Integer enabled;

    /**
     * 描述
     */
    @TableField("description")
    private String description;
}