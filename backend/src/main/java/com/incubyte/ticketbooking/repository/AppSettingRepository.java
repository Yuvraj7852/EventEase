package com.incubyte.ticketbooking.repository;

import com.incubyte.ticketbooking.entity.AppSetting;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AppSettingRepository extends JpaRepository<AppSetting, String> {
}
