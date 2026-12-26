package com.fleetpulse.coreapi.adapters.config;

import com.fleetpulse.coreapi.application.port.out.AccountPort;
import com.fleetpulse.coreapi.application.port.out.AlertPublisherPort;
import com.fleetpulse.coreapi.application.port.out.ChannelAccessPort;
import com.fleetpulse.coreapi.application.port.out.EmergencyContactPort;
import com.fleetpulse.coreapi.application.port.out.EmergencyEmailPort;
import com.fleetpulse.coreapi.application.port.out.IdentityProviderPort;
import com.fleetpulse.coreapi.application.port.out.LiveStatePort;
import com.fleetpulse.coreapi.application.port.out.MainAdminPort;
import com.fleetpulse.coreapi.application.port.out.PaymentGateway;
import com.fleetpulse.coreapi.application.port.out.PhoneLinkPort;
import com.fleetpulse.coreapi.application.port.out.ShareLinkPort;
import com.fleetpulse.coreapi.application.port.out.SignupPort;
import com.fleetpulse.coreapi.application.port.out.SosNoticePort;
import com.fleetpulse.coreapi.application.port.out.SosRepositoryPort;
import com.fleetpulse.coreapi.application.port.out.SubscriptionPort;
import com.fleetpulse.coreapi.application.port.out.UserDirectoryPort;
import com.fleetpulse.coreapi.application.port.out.UserProfilePort;
import com.fleetpulse.coreapi.application.port.out.VehicleCatalogPort;
import com.fleetpulse.coreapi.application.port.out.VehicleRegistryPort;
import com.fleetpulse.coreapi.application.port.out.WatchPort;
import com.fleetpulse.coreapi.application.usecase.AdvanceSubscriptionsUseCase;
import com.fleetpulse.coreapi.application.usecase.ArchiveVehicleUseCase;
import com.fleetpulse.coreapi.application.usecase.AttendSosUseCase;
import com.fleetpulse.coreapi.application.usecase.AuthorizeChannelSubscriptionUseCase;
import com.fleetpulse.coreapi.application.usecase.CheckWriteAccessUseCase;
import com.fleetpulse.coreapi.application.usecase.GetMeUseCase;
import com.fleetpulse.coreapi.application.usecase.HandlePaymentEventUseCase;
import com.fleetpulse.coreapi.application.usecase.LinkVehiclePhoneUseCase;
import com.fleetpulse.coreapi.application.usecase.ListVisibleVehiclesUseCase;
import com.fleetpulse.coreapi.application.usecase.ManageEmergencyContactUseCase;
import com.fleetpulse.coreapi.application.usecase.ManageSubscriptionUseCase;
import com.fleetpulse.coreapi.application.usecase.ManageUsersUseCase;
import com.fleetpulse.coreapi.application.usecase.PurgePendingAccountsUseCase;
import com.fleetpulse.coreapi.application.usecase.RegisterVehicleUseCase;
import com.fleetpulse.coreapi.application.usecase.RequireMainAdminUseCase;
import com.fleetpulse.coreapi.application.usecase.SendSosUseCase;
import com.fleetpulse.coreapi.application.usecase.SignupUseCase;
import com.fleetpulse.coreapi.application.usecase.StartCheckoutUseCase;
import com.fleetpulse.coreapi.application.usecase.UnlinkVehiclePhoneUseCase;
import com.fleetpulse.coreapi.application.usecase.UpdateVehicleUseCase;
import com.fleetpulse.coreapi.application.usecase.WatchVehicleUseCase;
import java.time.Clock;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class VehicleConfiguration {

    @Bean
    ListVisibleVehiclesUseCase listVisibleVehiclesUseCase(
            VehicleCatalogPort vehicleCatalog,
            LiveStatePort liveStatePort) {
        return new ListVisibleVehiclesUseCase(vehicleCatalog, liveStatePort, Clock.systemUTC());
    }

    @Bean
    AuthorizeChannelSubscriptionUseCase authorizeChannelSubscriptionUseCase(
            VehicleCatalogPort vehicleCatalog,
            ChannelAccessPort channelAccess) {
        return new AuthorizeChannelSubscriptionUseCase(vehicleCatalog, channelAccess);
    }

    @Bean
    CheckWriteAccessUseCase checkWriteAccessUseCase(AccountPort accounts) {
        return new CheckWriteAccessUseCase(accounts);
    }

    @Bean
    RegisterVehicleUseCase registerVehicleUseCase(AccountPort accounts, VehicleRegistryPort registry,
            ApplicationEventPublisher events) {
        return new RegisterVehicleUseCase(accounts, registry, events::publishEvent);
    }

    @Bean
    UpdateVehicleUseCase updateVehicleUseCase(AccountPort accounts, VehicleRegistryPort registry,
            ApplicationEventPublisher events) {
        return new UpdateVehicleUseCase(accounts, registry, events::publishEvent);
    }

    @Bean
    ArchiveVehicleUseCase archiveVehicleUseCase(AccountPort accounts, VehicleRegistryPort registry,
            LiveStatePort liveState, ApplicationEventPublisher events) {
        return new ArchiveVehicleUseCase(accounts, registry, liveState, events::publishEvent);
    }

    @Bean
    ManageUsersUseCase manageUsersUseCase(AccountPort accounts, IdentityProviderPort identity,
                                          UserDirectoryPort directory, ApplicationEventPublisher events) {
        return new ManageUsersUseCase(accounts, identity, directory, events::publishEvent);
    }

    @Bean
    LinkVehiclePhoneUseCase linkVehiclePhoneUseCase(PhoneLinkPort phones) {
        return new LinkVehiclePhoneUseCase(phones);
    }

    @Bean
    UnlinkVehiclePhoneUseCase unlinkVehiclePhoneUseCase(PhoneLinkPort phones) {
        return new UnlinkVehiclePhoneUseCase(phones);
    }

    @Bean
    WatchVehicleUseCase watchVehicleUseCase(WatchPort watches) {
        return new WatchVehicleUseCase(watches);
    }

    @Bean
    GetMeUseCase getMeUseCase(UserProfilePort profiles) {
        return new GetMeUseCase(profiles);
    }

    @Bean
    StartCheckoutUseCase startCheckoutUseCase(PaymentGateway paymentGateway, SubscriptionPort subscriptions) {
        return new StartCheckoutUseCase(paymentGateway, subscriptions);
    }

    @Bean
    SignupUseCase signupUseCase(SignupPort signupPort, IdentityProviderPort identity,
                                StartCheckoutUseCase startCheckout) {
        return new SignupUseCase(signupPort, identity, startCheckout);
    }

    @Bean
    ManageSubscriptionUseCase manageSubscriptionUseCase(SubscriptionPort subscriptions,
                                                        StartCheckoutUseCase startCheckout,
                                                        PaymentGateway paymentGateway,
                                                        VehicleRegistryPort registry, UserDirectoryPort users,
                                                        RequireMainAdminUseCase requireMainAdmin) {
        return new ManageSubscriptionUseCase(subscriptions, startCheckout, paymentGateway, registry, users,
                requireMainAdmin);
    }

    @Bean
    HandlePaymentEventUseCase handlePaymentEventUseCase(PaymentGateway paymentGateway,
                                                          SubscriptionPort subscriptions) {
        return new HandlePaymentEventUseCase(paymentGateway, subscriptions);
    }

    @Bean
    AdvanceSubscriptionsUseCase advanceSubscriptionsUseCase(SubscriptionPort subscriptions,
                                                            PaymentGateway paymentGateway) {
        return new AdvanceSubscriptionsUseCase(subscriptions, paymentGateway, Clock.systemUTC());
    }

    @Bean
    PurgePendingAccountsUseCase purgePendingAccountsUseCase(SignupPort signupPort, IdentityProviderPort identity,
                                                            StartCheckoutUseCase startCheckout) {
        return new PurgePendingAccountsUseCase(signupPort, identity, startCheckout, Clock.systemUTC());
    }

    @Bean
    RequireMainAdminUseCase requireMainAdminUseCase(MainAdminPort mainAdmins) {
        return new RequireMainAdminUseCase(mainAdmins);
    }

    @Bean
    EmergencyEmailPort emergencyEmailPort() {
        var log = org.slf4j.LoggerFactory.getLogger(EmergencyEmailPort.class);
        return new EmergencyEmailPort() {
            @Override
            public boolean isConfigured() {
                return false;
            }

            @Override
            public void sendSosAlert(com.fleetpulse.coreapi.domain.sos.EmergencyContact contact,
                                     String vehiclePlate, String trackingPath, java.time.Instant sentAt) {
                log.info("Emergency email port not configured (no mail adapter yet); plate={}", vehiclePlate);
            }
        };
    }

    @Bean
    SendSosUseCase sendSosUseCase(SosRepositoryPort sosRepo, SosNoticePort sosNotices, LiveStatePort liveState,
                                  AlertPublisherPort alertPublisher, EmergencyContactPort emergencyContacts,
                                  ShareLinkPort shareLinks, EmergencyEmailPort emergencyEmail) {
        return new SendSosUseCase(sosRepo, sosNotices, liveState, alertPublisher, emergencyContacts,
                shareLinks, emergencyEmail, Clock.systemUTC());
    }

    @Bean
    ManageEmergencyContactUseCase manageEmergencyContactUseCase(AccountPort accounts, SosRepositoryPort sosRepo,
                                                                EmergencyContactPort contacts) {
        return new ManageEmergencyContactUseCase(accounts, sosRepo, contacts);
    }

    @Bean
    AttendSosUseCase attendSosUseCase(AccountPort accounts, SosRepositoryPort sosRepo,
                                      AlertPublisherPort alertPublisher) {
        return new AttendSosUseCase(accounts, sosRepo, alertPublisher, Clock.systemUTC());
    }
}
