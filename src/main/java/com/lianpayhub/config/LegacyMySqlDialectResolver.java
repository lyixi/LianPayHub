package com.lianpayhub.config;

import org.hibernate.community.dialect.MySQLLegacyDialect;
import org.hibernate.dialect.Dialect;
import org.hibernate.engine.jdbc.dialect.spi.DialectResolutionInfo;
import org.hibernate.engine.jdbc.dialect.spi.DialectResolver;

/** Use the community dialect only on the existing MySQL 5.7 deployment. */
public final class LegacyMySqlDialectResolver implements DialectResolver {
    @Override
    public Dialect resolveDialect(DialectResolutionInfo info) {
        if ("MySQL".equalsIgnoreCase(info.getDatabaseName())
                && info.getDatabaseMajorVersion() == 5 && info.getDatabaseMinorVersion() == 7) {
            return new MySQLLegacyDialect(info);
        }
        return null;
    }
}
