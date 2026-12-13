package it.chalmers.commit.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.Length;

/** One kind of ticket for an event, for example "With alcohol", with its own price in kronor. */
@Entity
@Table(name = "ticket_options")
public class TicketOption {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(nullable = false, length = Length.LONG32)
  private String name;

  @Column(nullable = false)
  private int price;

  /** For Hibernate, which fills in the fields itself. */
  protected TicketOption() {}

  TicketOption(String name, int price) {
    change(name, price);
  }

  void change(String name, int price) {
    if (name == null || name.isBlank()) {
      throw new IllegalArgumentException("Ticket name must not be blank");
    }
    if (price < 0) {
      throw new IllegalArgumentException("Ticket price cannot be negative");
    }
    this.name = name.strip();
    this.price = price;
  }

  public Long getId() {
    return id;
  }

  public String getName() {
    return name;
  }

  public int getPrice() {
    return price;
  }
}
