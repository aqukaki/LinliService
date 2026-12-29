package cn.linli;

import com.baomidou.mybatisplus.annotation.*;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

import org.apache.ibatis.annotations.Mapper;

@TableName("sys_user")
public class Account {
    @TableId(type = IdType.AUTO)
    public Long id;

    public String username, name, phone, passwordHash, status;
    public Long houseId, roleId;
    public Boolean mustChangePassword;
    public Integer sessionVersion, version;
}

@Mapper
interface AccountMapper extends BaseMapper<Account> {}
