package __PKG__.domain;

import jakarta.persistence.*;

/** A form of this application (seeded from the generated registry); the Super Admin can enable or disable it. */
@Entity
@Table(name = "app_form")
public class AppForm {

    @Id
    @Column(name = "form_key", length = 80)
    public String formKey;

    @Column(name = "name", length = 160, nullable = false)
    public String name;

    @Column(name = "description", length = 1000)
    public String description;

    @Column(name = "enabled", nullable = false)
    public boolean enabled;

    @Column(name = "sort_order", nullable = false)
    public int sortOrder;
}
