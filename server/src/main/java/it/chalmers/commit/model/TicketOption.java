package it.chalmers.commit.model;

import static it.chalmers.commit.model.Text.requireText;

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
    validate(name, price);
    this.name = name.strip();
    this.price = price;
  }

  /** Throws {@link IllegalArgumentException} if a ticket cannot have the name or the price. */
  static void validate(String name, int price) {
    requireText(name, "Ticket name");
    if (price < 0) {
      throw new IllegalArgumentException("Ticket price cannot be negative");
    }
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
