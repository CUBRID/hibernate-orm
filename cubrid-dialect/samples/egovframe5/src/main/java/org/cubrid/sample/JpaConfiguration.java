package org.cubrid.sample;

import java.util.Properties;

import javax.sql.DataSource;

import jakarta.persistence.EntityManagerFactory;

import org.apache.commons.dbcp2.BasicDataSource;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import org.springframework.transaction.annotation.EnableTransactionManagement;

/**
 * The layout of the JPA configuration of eGovFrame 5.0.2.
 */
@Configuration
@EnableJpaRepositories
@EnableTransactionManagement
public class JpaConfiguration {

	@Bean(destroyMethod = "close")
	public BasicDataSource dataSource() {
		final BasicDataSource dataSource = new BasicDataSource();
		dataSource.setDriverClassName( "cubrid.jdbc.driver.CUBRIDDriver" );
		dataSource.setUrl( "jdbc:cubrid:localhost:33000:hibernate_orm:::?charSet=utf-8" );
		dataSource.setUsername( "hibernate_orm_test" );
		dataSource.setPassword( "hibernate_orm_test" );
		return dataSource;
	}

	@Bean
	public LocalContainerEntityManagerFactoryBean entityManagerFactory(DataSource dataSource, Environment env) {
		final HibernateJpaVendorAdapter vendorAdapter = new HibernateJpaVendorAdapter();
		//eGovFrame names the dialect here. It may stay unset, or keep the name used with eGovFrame 4:
		//org.hibernate.dialect.CUBRIDDialect
		vendorAdapter.setDatabasePlatform( env.getProperty( "jpa.database" ) );
		vendorAdapter.setShowSql( true );

		final Properties properties = new Properties();
		properties.put( "hibernate.hbm2ddl.auto", "create-drop" );

		final LocalContainerEntityManagerFactoryBean factory = new LocalContainerEntityManagerFactoryBean();
		factory.setDataSource( dataSource );
		factory.setPackagesToScan( "org.cubrid.sample" );
		factory.setJpaVendorAdapter( vendorAdapter );
		factory.setJpaProperties( properties );
		return factory;
	}

	@Bean
	public JpaTransactionManager transactionManager(EntityManagerFactory entityManagerFactory) {
		return new JpaTransactionManager( entityManagerFactory );
	}
}
