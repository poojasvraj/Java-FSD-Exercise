package com.ridehailing.service;

import com.ridehailing.model.common.Location;
import com.ridehailing.model.user.Customer;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** Registers customers and finds them again. */
public class CustomerService {
    private final Map<String, Customer> customers = new LinkedHashMap<>();

    public Customer register(String name, String phone, String upiId, Location home) {
        Customer customer = new Customer(name, phone, upiId, home);
        customers.put(customer.getId(), customer);
        return customer;
    }

    public Customer find(String id) {
        Customer customer = customers.get(id);
        if (customer == null) {
            throw new IllegalArgumentException("No customer " + id);
        }
        return customer;
    }

    public Collection<Customer> all() {
        return Collections.unmodifiableCollection(customers.values());
    }
}
