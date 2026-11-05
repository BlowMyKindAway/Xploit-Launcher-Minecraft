package net.xploitlauncher.ui.notification;

import net.xploitlauncher.ui.images.ImageIcon;
import net.xploitlauncher.ui.images.Images;
import net.xploitlauncher.ui.swing.extended.ExtendedButton;

class NotificationIcon extends ImageIcon {
    final ExtendedButton parent;
    final String id;

    NotificationIcon(String id, Notification notification, int iconSize, ExtendedButton parent) {
        super(notification.image, iconSize);
        this.id = id;
        this.parent = parent;
    }
}
