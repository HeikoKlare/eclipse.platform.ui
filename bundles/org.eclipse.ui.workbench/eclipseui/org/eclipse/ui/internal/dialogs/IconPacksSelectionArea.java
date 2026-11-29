/*******************************************************************************
 * Copyright (c) 2026 Vector Informatik GmbH and others.
 *
 * This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License 2.0
 * which accompanies this distribution, and is available at
 * https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 *******************************************************************************/
package org.eclipse.ui.internal.dialogs;

import static org.eclipse.swt.events.SelectionListener.widgetSelectedAdapter;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.eclipse.core.runtime.Platform;
import org.eclipse.core.runtime.preferences.InstanceScope;
import org.eclipse.e4.ui.internal.iconpacks.IconPack;
import org.eclipse.e4.ui.internal.iconpacks.IconPackPreferences;
import org.eclipse.e4.ui.internal.iconpacks.IconPackRegistry;
import org.eclipse.jface.fieldassist.ControlDecoration;
import org.eclipse.jface.fieldassist.FieldDecorationRegistry;
import org.eclipse.jface.layout.GridDataFactory;
import org.eclipse.jface.layout.GridLayoutFactory;
import org.eclipse.jface.viewers.ArrayContentProvider;
import org.eclipse.jface.viewers.CheckboxTableViewer;
import org.eclipse.jface.viewers.ColumnLabelProvider;
import org.eclipse.jface.viewers.ColumnViewerToolTipSupport;
import org.eclipse.osgi.util.NLS;
import org.eclipse.swt.SWT;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.Table;
import org.eclipse.ui.internal.WorkbenchMessages;
import org.eclipse.ui.internal.WorkbenchPlugin;
import org.osgi.service.prefs.BackingStoreException;

/**
 * Area of the appearance preference page to enable installed icon packs and to
 * define their order of precedence. Changes take effect after a restart.
 */
class IconPacksSelectionArea {

	private static final int VISIBLE_ROWS = 4;

	private final IconPackPreferences preferences = new IconPackPreferences(Platform.getPreferencesService(),
			InstanceScope.INSTANCE);
	private final IconPackRegistry registry = new IconPackRegistry(Platform.getExtensionRegistry(), preferences);

	private final List<IconPack> iconPacks = new ArrayList<>();

	private CheckboxTableViewer viewer;
	private ControlDecoration changeDecoration;
	private Button upButton;
	private Button downButton;

	/**
	 * Creates the area as rows spanning both columns of the given two-column
	 * composite. Nothing is created if no icon packs are installed.
	 *
	 * @param parent the composite with a two-column grid layout
	 */
	void createContents(Composite parent) {
		List<IconPack> available = registry.getIconPacks();
		if (available.isEmpty()) {
			return;
		}
		createLabel(parent, ""); //$NON-NLS-1$
		createLabel(parent, WorkbenchMessages.IconPacksPreference_label);

		Composite composite = new Composite(parent, SWT.NONE);
		GridLayoutFactory.fillDefaults().numColumns(2).applyTo(composite);
		GridDataFactory.fillDefaults().grab(true, false).span(2, 1).applyTo(composite);

		viewer = CheckboxTableViewer.newCheckList(composite, SWT.BORDER | SWT.SINGLE | SWT.FULL_SELECTION);
		viewer.setContentProvider(ArrayContentProvider.getInstance());
		viewer.setLabelProvider(new ColumnLabelProvider() {
			@Override
			public String getText(Object element) {
				return ((IconPack) element).getName();
			}

			@Override
			public String getToolTipText(Object element) {
				IconPack iconPack = (IconPack) element;
				String providedBy = NLS.bind(WorkbenchMessages.IconPacksPreference_providedBy,
						iconPack.getContributorName());
				String description = iconPack.getDescription();
				return description == null || description.isBlank() ? providedBy : description + '\n' + providedBy;
			}
		});
		ColumnViewerToolTipSupport.enableFor(viewer);
		viewer.addSelectionChangedListener(e -> updateButtons());
		viewer.addCheckStateListener(e -> updateChangeDecoration());
		Table table = viewer.getTable();
		int height = table.getItemHeight() * VISIBLE_ROWS;
		// leave room for the decoration
		int indent = FieldDecorationRegistry.getDefault().getMaximumDecorationWidth();
		GridDataFactory.fillDefaults().grab(true, false).hint(SWT.DEFAULT, height).indent(indent, 0).applyTo(table);
		changeDecoration = new ControlDecoration(table, SWT.TOP | SWT.LEFT);
		changeDecoration.setDescriptionText(WorkbenchMessages.IconPacksPreference_restartMessage);
		changeDecoration.setImage(FieldDecorationRegistry.getDefault()
				.getFieldDecoration(FieldDecorationRegistry.DEC_WARNING).getImage());
		changeDecoration.hide();

		Composite buttons = new Composite(composite, SWT.NONE);
		GridLayoutFactory.fillDefaults().applyTo(buttons);
		GridDataFactory.fillDefaults().align(SWT.FILL, SWT.BEGINNING).applyTo(buttons);
		upButton = createButton(buttons, WorkbenchMessages.IconPacksPreference_upButton, -1);
		downButton = createButton(buttons, WorkbenchMessages.IconPacksPreference_downButton, 1);

		setInput(available, preferences.getEnabledIconPackIds());
	}

	private static void createLabel(Composite parent, String text) {
		Label label = new Label(parent, SWT.NONE);
		label.setText(text);
		GridDataFactory.swtDefaults().span(2, 1).applyTo(label);
	}

	private Button createButton(Composite parent, String text, int offset) {
		Button button = new Button(parent, SWT.PUSH);
		button.setText(text);
		GridDataFactory.fillDefaults().applyTo(button);
		button.addSelectionListener(widgetSelectedAdapter(e -> moveSelection(offset)));
		return button;
	}

	/**
	 * Shows the enabled packs first, in the order of their precedence, followed by
	 * the disabled packs sorted by name.
	 */
	private void setInput(List<IconPack> available, List<String> enabledIds) {
		List<IconPack> enabled = getIconPacks(available, enabledIds);
		iconPacks.clear();
		iconPacks.addAll(enabled);
		available.stream().filter(iconPack -> !enabledIds.contains(iconPack.getId())).forEach(iconPacks::add);
		viewer.setInput(iconPacks);
		viewer.setCheckedElements(enabled.toArray());
		updateButtons();
		updateChangeDecoration();
	}

	/**
	 * @return the packs with the given IDs, in the order of the IDs; IDs of packs
	 *         that are not installed are ignored
	 */
	private static List<IconPack> getIconPacks(List<IconPack> available, List<String> ids) {
		return ids.stream()
				.flatMap(id -> available.stream().filter(iconPack -> iconPack.getId().equals(id)).findFirst().stream())
				.toList();
	}

	private void moveSelection(int offset) {
		IconPack selected = getSelectedIconPack();
		if (selected == null) {
			return;
		}
		int index = iconPacks.indexOf(selected);
		int newIndex = index + offset;
		if (newIndex < 0 || newIndex >= iconPacks.size()) {
			return;
		}
		Object[] checked = viewer.getCheckedElements();
		iconPacks.remove(index);
		iconPacks.add(newIndex, selected);
		viewer.refresh();
		viewer.setCheckedElements(checked);
		updateButtons();
		updateChangeDecoration();
	}

	private IconPack getSelectedIconPack() {
		Object selected = viewer.getStructuredSelection().getFirstElement();
		return selected instanceof IconPack iconPack ? iconPack : null;
	}

	private void updateButtons() {
		IconPack selected = getSelectedIconPack();
		int index = selected == null ? -1 : iconPacks.indexOf(selected);
		upButton.setEnabled(index > 0);
		downButton.setEnabled(index >= 0 && index < iconPacks.size() - 1);
	}

	private void updateChangeDecoration() {
		if (isChanged()) {
			changeDecoration.show();
		} else {
			changeDecoration.hide();
		}
	}

	private List<String> getEnabledIds() {
		List<Object> checked = Arrays.asList(viewer.getCheckedElements());
		return iconPacks.stream().filter(checked::contains).map(IconPack::getId).toList();
	}

	/**
	 * @return the IDs of the stored enabled packs that are installed, so that
	 *         uninstalled packs remaining in the preference do not count as a
	 *         change
	 */
	private List<String> getStoredEnabledIds() {
		return getIconPacks(iconPacks, preferences.getEnabledIconPackIds()).stream().map(IconPack::getId).toList();
	}

	private boolean isChanged() {
		return viewer != null && !getEnabledIds().equals(getStoredEnabledIds());
	}

	/**
	 * Restores the icon packs enabled by default for the product.
	 */
	void performDefaults() {
		if (viewer != null) {
			setInput(registry.getIconPacks(), preferences.getDefaultEnabledIconPackIds());
		}
	}

	/**
	 * Stores the enabled icon packs.
	 *
	 * @return whether the enabled icon packs changed, so that a restart is required
	 */
	boolean performOk() {
		if (!isChanged()) {
			return false;
		}
		try {
			preferences.setEnabledIconPackIds(getEnabledIds());
		} catch (BackingStoreException e) {
			WorkbenchPlugin.log("Failed to store the enabled icon packs", e); //$NON-NLS-1$
			return false;
		}
		changeDecoration.hide();
		return true;
	}
}
