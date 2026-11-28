package tr.com.yavuzduran.customer.dto;

import java.util.List;

public record CustomerListResponse(List<CustomerResponse> items, long total, int page, int size) {
}
