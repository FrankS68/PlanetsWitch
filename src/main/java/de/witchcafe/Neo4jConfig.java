package de.witchcafe;

import org.neo4j.driver.Driver;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.data.neo4j.core.DatabaseSelectionProvider;
import org.springframework.data.neo4j.core.Neo4jClient;
import org.springframework.data.neo4j.core.Neo4jOperations;
import org.springframework.data.neo4j.core.Neo4jTemplate;
import org.springframework.data.neo4j.core.mapping.Neo4jMappingContext;
import org.springframework.data.neo4j.core.transaction.Neo4jTransactionManager;
import org.springframework.data.neo4j.repository.config.EnableNeo4jRepositories;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.transaction.PlatformTransactionManager;

import jakarta.persistence.EntityManagerFactory;

/**
 * Lets Neo4j (planets data) and JPA (users of witch-auth) live side by side, like in knownet.
 * The JPA transaction manager is the default because witch-auth uses a plain @Transactional;
 * code working on the graph names "neo4jTransactionManager".
 */
@Configuration
@EnableNeo4jRepositories(basePackages = "de.witchcafe.planets",
		transactionManagerRef = "neo4jTransactionManager", neo4jTemplateRef = "neo4jTemplate")
public class Neo4jConfig {

	@Bean("transactionManager")
	@Primary
	PlatformTransactionManager jpaTransactionManager(EntityManagerFactory entityManagerFactory) {
		return new JpaTransactionManager(entityManagerFactory);
	}

	@Bean("neo4jTransactionManager")
	Neo4jTransactionManager neo4jTransactionManager(Driver driver, DatabaseSelectionProvider databases) {
		return new Neo4jTransactionManager(driver, databases);
	}

	@Bean("neo4jTemplate")
	Neo4jOperations neo4jTemplate(Neo4jClient client, Neo4jMappingContext mappingContext,
			Neo4jTransactionManager neo4jTransactionManager) {
		return new Neo4jTemplate(client, mappingContext, neo4jTransactionManager);
	}
}
