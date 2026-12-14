package com.mediconnect.spring;

import org.hibernate.dialect.MySQLDialect;
import org.hibernate.engine.jdbc.dialect.spi.DialectResolutionInfo;

/**
 * Saves every enum as VARCHAR(20), like the OSGi modules do. Otherwise Hibernate uses MySQL's own "enum"
 * type, which refuses a value that is added to the enum later. Used through application.properties.
 */
public class TextEnumDialect extends MySQLDialect {

    public TextEnumDialect(DialectResolutionInfo info) {
        super(info);
    }

    @Override
    public String getEnumTypeDeclaration(String[] values) {
        return "varchar(20)";
    }
}
