package net.gourram.customerservice.service;

import net.gourram.customerservice.entities.Customer;
import net.gourram.customerservice.repository.CustomerRepository;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class CustomerService {
    private CustomerRepository customerRepository;

    public CustomerService(CustomerRepository customerRepository) {
        this.customerRepository = customerRepository;
    }

    @McpTool(name = "getAllCustomers", description = "Get the list of all customers of the bank")
    public List<Customer> getAllCustomers() {
        return customerRepository.findAll();
    }

    @McpTool(name = "findCustomerById", description = "Find one customer by its id")
    public Customer findCustomerById(@McpToolParam(description = "The customer id, for example 1") Long id) {
        return customerRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Customer Not Found"));
    }

    public Customer saveCustomer(Customer customer) {
        return customerRepository.save(customer);
    }

    public Customer createCustomer(@McpToolParam(description = "The customer name") String name,
                                   @McpToolParam(description = "The customer email") String email) {
        return saveCustomer(Customer.builder().name(name).email(email).build());
    }
}
