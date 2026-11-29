package com.realnike.config;

import org.hibernate.boot.model.naming.Identifier;
import org.hibernate.boot.model.naming.CamelCaseToUnderscoresNamingStrategy;
import org.hibernate.engine.jdbc.env.spi.JdbcEnvironment;

public class CustomPhysicalNamingStrategy
        extends CamelCaseToUnderscoresNamingStrategy {

    @Override
    public Identifier toPhysicalColumnName(
            Identifier name,
            JdbcEnvironment jdbcEnvironment) {

        if (name != null && name.getText().endsWith("ID")) {
            return name;
        }

        return super.toPhysicalColumnName(name, jdbcEnvironment);
    }
}