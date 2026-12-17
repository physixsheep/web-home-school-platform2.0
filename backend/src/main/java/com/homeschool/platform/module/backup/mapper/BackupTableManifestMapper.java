package com.homeschool.platform.module.backup.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.homeschool.platform.module.backup.entity.BackupTableManifest;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface BackupTableManifestMapper extends BaseMapper<BackupTableManifest> {
}
