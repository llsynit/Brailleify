package application.ui.template;


import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.daisy.streamline.api.config.ConfigurationDetails;
import org.daisy.streamline.api.config.ConfigurationsCatalogService;
import org.daisy.streamline.api.config.ConfigurationsProviderException;

import application.common.Singleton;
import application.l10n.Messages;
import application.ui.preview.StatpedTemplates;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Alert.AlertType;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

/**
 * Provides a controller for a template view.
 * @author Joel Håkansson
 *
 */
public class TemplateController {
	private static final Logger logger = Logger.getLogger(TemplateController.class.getCanonicalName());
	@FXML private VBox templates;
	@FXML private Label title;
	private Optional<Map<String, Object>> selected = Optional.empty();
	
	/**
	 * Creates a new template controller.
	 */
	public TemplateController() {
		
	}
	
	private boolean isEmpty() {
		return getConfigurationsCatalog().getConfigurationDetails().isEmpty();
	}

	// Statped's templates, which showDotifyTemplatesOnly() hides
	private final List<Node> statpedItems = new ArrayList<>();
	private boolean dotifyOnly = false;

	@FXML void initialize() {
		{
			ConfigurationItem item = new ConfigurationItem(Messages.LABEL_EMPTY.localize(), "", false);
			item.setApplyAction(ev -> {
				selected = Optional.of(Collections.emptyMap());
				closeWindow();
			});
			addItem(item);
		}
		if (!isEmpty()) {
			getConfigurationsCatalog().getConfigurationDetails().stream()
					// Statped's templates first, then the others by name
					.sorted(Comparator.comparing((ConfigurationDetails c) -> !c.getKey().startsWith(StatpedTemplates.KEY_PREFIX))
							.thenComparing(ConfigurationDetails::getNiceName))
					.forEach(conf->{
						boolean removable = getConfigurationsCatalog().isRemovable(conf.getKey());
						ConfigurationItem item = new ConfigurationItem(conf.getNiceName(), conf.getDescription(), removable);
						if (StatpedTemplates.isStatpedTemplate(conf.getKey())) {
							statpedItems.add(item);
						}
						item.setApplyAction(ev -> {
							String key = conf.getKey();
							try {
								selected = Optional.of(getConfigurationsCatalog().getConfiguration(key));
							} catch (ConfigurationsProviderException e) {
								logger.log(Level.WARNING, "Failed to load configuration with key: " + selected, e);
								selected = Optional.empty();
							}
							((Stage)templates.getScene().getWindow()).close();
						});
						if (removable) {
							item.setRemoveAction(ev -> {
								Platform.runLater(()->{
									Alert alert = new Alert(AlertType.CONFIRMATION, Messages.MESSAGE_CONFIRM_DELETE.localize(conf.getNiceName()), ButtonType.OK, ButtonType.CANCEL);
						    		alert.showAndWait();
						    		if (alert.getResult().equals(ButtonType.OK)) { 
						    			getConfigurationsCatalog().removeConfiguration(conf.getKey());
						    			templates.getChildren().remove(item);
						    		}
								});
							});
						}
						addItem(item);
			});
		}
	}

	private ConfigurationsCatalogService getConfigurationsCatalog() {
		return Singleton.getInstance().getConfigurationsCatalog();
	}

	@FXML void closeWindow() {
		((Stage)templates.getScene().getWindow()).close();
	}
	
	void setHeading(String value) {
		title.setText(value);
	}

	boolean hasTemplates() {
		if (dotifyOnly) {
			return getConfigurationsCatalog().getConfigurationDetails().stream()
					.anyMatch(c -> !StatpedTemplates.isStatpedTemplate(c.getKey()));
		}
		return !isEmpty();
	}

	/**
	 * Shows only Dotify's templates: Statped's templates are for Word, ODT and XHTML documents,
	 * which are converted with the DAISY Pipeline, not with Dotify.
	 */
	void showDotifyTemplatesOnly() {
		dotifyOnly = true;
		templates.getChildren().removeAll(statpedItems);
	}
	
	Optional<Map<String, Object>> getSelectedConfiguration() {
		return selected;
	}

	private void addItem(Node item) {
		VBox.setMargin(item, new Insets(0, 0, 10, 0));
		templates.getChildren().add(item);
	}
}
