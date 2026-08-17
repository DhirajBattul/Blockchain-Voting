package com.dhiraj.blockchain_voting.dto.response;

import lombok.Builder;
import lombok.Data;

import java.util.List;

/**
 * Generic pagination wrapper used by GET /api/v1/elections?page=0&size=10
 *
 * Mirrors Spring's Page<T> structure so the frontend TypeScript type
 * maps directly:
 *
 *   interface PagedResponse<T> {
 *     content: T[];
 *     page: number;
 *     size: number;
 *     totalElements: number;
 *     totalPages: number;
 *     last: boolean;
 *   }
 */
@Data
@Builder
public class PagedResponse<T> {
    private List<T> content;
    private int     page;
    private int     size;
    private long    totalElements;
    private int     totalPages;
    private boolean last;
    private boolean first;
}