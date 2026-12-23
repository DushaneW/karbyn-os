# Modules listed here must also be in product_image_defaults, see patches/build/make.
PRODUCT_PACKAGES += \
    KarbynCalls \
    KarbynFirewall \
    KarbynHome \
    KarbynMessages \
    KarbynNotes \
    KarbynPhone \
    KarbynSafeShare \
    KarbynSetup \
    KarbynShield \
    KarbynSms \
    KarbynStore \
    KarbynVault \
    default-permissions-karbyn.xml \
    initial-package-state-karbyn.xml \

PRODUCT_PACKAGE_OVERLAYS += vendor/karbyn/overlay

# USB carries power only, also while the phone is unlocked. The USB HAL reads this property too.
# Development builds keep the port open for adb.
ifeq ($(TARGET_BUILD_VARIANT),user)
PRODUCT_PRODUCT_PROPERTIES += persist.security.usb_mode=1
endif
