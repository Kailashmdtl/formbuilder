package __PKG__.domain;

import jakarta.persistence.*;

/** A system setting changed by the Super Admin; overrides the generated default. */
@Entity
@Table(name = "app_setting")
public class AppSetting {

    @Id
    @Column(name = "setting_key", length = 100)
    public String key;

    @Column(name = "setting_value", length = 2000)
    public String value;
}
