package com.example.secureroute.data.model;

import java.util.Collections;
import java.util.List;

public class PageResult<T> {
    public List<T> items = Collections.emptyList();
    public int page;
    public int size;
    public long totalElements;
    public int totalPages;
}
