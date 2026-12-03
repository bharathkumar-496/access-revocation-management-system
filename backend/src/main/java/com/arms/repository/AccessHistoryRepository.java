package com.arms.repository;

import com.arms.entity.AccessHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface AccessHistoryRepository extends JpaRepository<AccessHistory, Long> {

    @Query("select h from AccessHistory h join fetch h.user join fetch h.performedBy order by h.createdAt desc, h.id desc")
    List<AccessHistory> findAllWithUsers();

    @Query("select h from AccessHistory h join fetch h.user join fetch h.performedBy "
            + "where h.user.id = :userId order by h.createdAt desc, h.id desc")
    List<AccessHistory> findByUserIdWithUsers(Long userId);
}
